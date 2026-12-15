package com.topgames.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import topofflinegames.composeapp.generated.resources.Res
import topofflinegames.composeapp.generated.resources.app_icon_vault

@Composable
fun TopOfflineGamesApp(
    store: TopGamesStore,
    autoAdvanceSplash: Boolean = true,
    initialOnboardingPage: Int = 0
) {
    val state by store.state.collectAsState()
    val themeMode = VaultThemeMode.fromId(state.config.themeModeId)
    // Preserve exact scroll position on every tab when returning from any game!
    val tabGridStates = remember { VaultTab.entries.associateWith { androidx.compose.foundation.lazy.grid.LazyGridState() } }

    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage != null) {
            delay(2000L)
            store.clearToast()
        }
    }

    TopOfflineGamesTheme(themeMode = themeMode) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isDesktop = maxWidth >= 840.dp
                AnimatedContent(
                    targetState = state.currentScreen,
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                    },
                    label = "VaultScreenCrossfade"
                ) { screen ->
                    when (screen) {
                        VaultScreen.SPLASH -> VaultSplashScreen(
                            autoAdvance = autoAdvanceSplash,
                            onFinished = { store.finishSplash() }
                        )
                        VaultScreen.ONBOARDING -> VaultOnboardingScreen(
                            initialPage = initialOnboardingPage,
                            onFinish = { store.completeOnboarding() }
                        )
                        VaultScreen.HOME -> VaultHomeHubScreen(
                            state = state,
                            store = store,
                            gridState = tabGridStates[state.activeTab] ?: tabGridStates.getValue(VaultTab.HOME)
                        )
                        VaultScreen.GAME -> VaultGameHostScreen(state = state, store = store)
                        VaultScreen.SETTINGS -> VaultSettingsScreen(state = state, store = store)
                        VaultScreen.PAYWALL -> VaultPaywallScreen(state = state, store = store)
                        VaultScreen.TROPHY_VAULT -> VaultTrophyAndSkinScreen(state = state, store = store)
                    }
                }

                AnimatedVisibility(
                    visible = state.toastMessage != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = if (isDesktop) {
                        Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 22.dp)
                    } else {
                        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = if (state.currentScreen == VaultScreen.HOME) 82.dp else 18.dp
                        )
                    }
                ) {
                    state.toastMessage?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF0F172A).copy(alpha = 0.95f),
                            border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.35f)),
                            shadowElevation = 8.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.EmojiEvents, null, tint = VaultPalette.Gold, modifier = Modifier.size(16.dp))
                                Text(msg, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultSplashScreen(autoAdvance: Boolean, onFinished: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "vaultSplash")
    val lift by inf.animateFloat(
        initialValue = -5f, targetValue = 5f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "lift"
    )
    val scale by inf.animateFloat(
        initialValue = 0.985f, targetValue = 1.015f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "scale"
    )

    if (autoAdvance) {
        LaunchedEffect(Unit) {
            delay(1250L)
            onFinished()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF090E1C), Color(0xFF131B33), Color(0xFF0B1020))))
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(34.dp),
                color = Color(0xFF11182D),
                shadowElevation = 18.dp,
                border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.45f)),
                modifier = Modifier.size(144.dp).scale(scale).graphicsLayer { translationY = lift }
            ) {
                Image(
                    painter = painterResource(Res.drawable.app_icon_vault),
                    contentDescription = "Top Offline Games",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Top Offline Games", fontSize = 30.sp, fontWeight = FontWeight.Black, color = Color.White, letterSpacing = (-0.5).sp)
                Text("${GameCatalog500.distinctGameCount} Distinct Ad-Free Games • Thinking AI Bot • 0% Wi-Fi", fontSize = 14.sp, color = Color(0xFF94A3B8), textAlign = TextAlign.Center)
            }
            Surface(
                shape = CircleShape,
                color = VaultPalette.Gold.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.35f))
            ) {
                Text(
                    "ZERO ADS • ZERO INTERNET • INFINITE PLAY",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.0.sp,
                    color = VaultPalette.Gold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }
    }
}

private data class VaultOnboardSlide(
    val badge: String,
    val title: String,
    val body: String,
    val chips: List<String>,
    val accent: Color
)

@Composable
private fun VaultOnboardingScreen(initialPage: Int = 0, onFinish: () -> Unit) {
    val totalCount = GameCatalog500.distinctGameCount
    val slides = remember(totalCount) {
        listOf(
            VaultOnboardSlide(
                "$totalCount OFFLINE GAMES • 1 APP",
                "Every Top Puzzle, Arcade &\nAntistress Game, Ad-Free",
                "Play 4P Ludo, Snakes & Ladders, Chess AI, 8-Ball Pool, Air Hockey, Sudoku, Solitaire, Trivia, Music & Zen toys with zero video ads.",
                listOf("$totalCount Games", "Zero Ads", "Zero Wi-Fi"),
                VaultPalette.Indigo
            ),
            VaultOnboardSlide(
                "REAL THINKING AI BOT",
                "Outsmart an Offline\nAlpha-Beta Chess Bot",
                "Challenge a real thinking Minimax AI across Chess, Checkers, Reversi, Four-in-a-Row, Dots & Boxes, Mancala & more — plus 2-Player mode.",
                listOf("Chess AI", "3 Elo Tiers", "2P Pass & Play"),
                VaultPalette.Gold
            ),
            VaultOnboardSlide(
                "DAILY BRAIN SHORTS",
                "2-Minute Commute\nDaily Challenges",
                "Fresh deterministic daily seeds for Crown Queens, Sun & Moon, Path Zip, Five-Letter Guess, and Word Links — works underground & in airplane mode.",
                listOf("Daily Streak", "Crown Queens", "Path Zip"),
                VaultPalette.Emerald
            ),
            VaultOnboardSlide(
                "BUILT FOR FLIGHTS & DESKTOP",
                "OLED Dark, Unlimited\nUndo & Desktop Studio",
                "Engineered for ultra-low battery drain on Android, iOS, macOS, and Windows with keyboard shortcuts, OLED Dark, Paper & Club Felt themes.",
                listOf("OLED Dark", "Unlimited Undo", "All Devices"),
                VaultPalette.Sky
            )
        )
    }
    var page by remember { mutableStateOf(initialPage.coerceIn(0, slides.lastIndex)) }
    val slide = slides[page]

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        val isWide = maxWidth >= 780.dp
        if (isWide) {
            Column(
                modifier = Modifier.widthIn(max = 1000.dp).fillMaxSize().padding(horizontal = 36.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        slides.indices.forEach { idx ->
                            Box(
                                Modifier.height(7.dp).width(if (idx == page) 28.dp else 8.dp)
                                    .clip(CircleShape)
                                    .background(if (idx == page) slide.accent else MaterialTheme.colorScheme.outline)
                            )
                        }
                    }
                    TextButton(onClick = onFinish) { Text("Skip", fontWeight = FontWeight.SemiBold) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(38.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Surface(
                            shape = RoundedCornerShape(34.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.5.dp, slide.accent.copy(alpha = 0.45f)),
                            shadowElevation = 14.dp,
                            modifier = Modifier.heightIn(max = 440.dp).aspectRatio(1f)
                        ) {
                            Image(
                                painter = painterResource(Res.drawable.app_icon_vault),
                                contentDescription = slide.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Surface(shape = CircleShape, color = slide.accent.copy(alpha = 0.16f)) {
                            Text(slide.badge, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp, color = slide.accent, modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp))
                        }
                        Text(slide.title, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onBackground)
                        Text(slide.body, fontSize = 15.sp, lineHeight = 23.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            slide.chips.forEach { chip ->
                                Surface(
                                    modifier = Modifier.weight(1f).height(38.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(chip, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (page > 0) {
                                OutlinedButton(onClick = { page -= 1 }, shape = RoundedCornerShape(14.dp), modifier = Modifier.height(50.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous")
                                }
                            }
                            Button(
                                onClick = { if (page < slides.lastIndex) page += 1 else onFinish() },
                                modifier = Modifier.weight(1f).height(50.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = slide.accent, contentColor = Color.White)
                            ) {
                                Text(if (page < slides.lastIndex) "Continue" else "Enter the $totalCount-Game Vault", fontSize = 15.sp, fontWeight = FontWeight.Black)
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        } else {
            Column(
                modifier = Modifier.widthIn(max = 500.dp).fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        slides.indices.forEach { idx ->
                            Box(Modifier.height(6.dp).width(if (idx == page) 24.dp else 7.dp).clip(CircleShape).background(if (idx == page) slide.accent else MaterialTheme.colorScheme.outline))
                        }
                    }
                    TextButton(onClick = onFinish) { Text("Skip", fontWeight = FontWeight.SemiBold) }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Surface(
                        shape = RoundedCornerShape(30.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.5.dp, slide.accent.copy(alpha = 0.45f)),
                        shadowElevation = 10.dp,
                        modifier = Modifier.heightIn(max = 260.dp).aspectRatio(1f)
                    ) {
                        Image(painter = painterResource(Res.drawable.app_icon_vault), contentDescription = slide.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                    Surface(shape = CircleShape, color = slide.accent.copy(alpha = 0.16f)) {
                        Text(slide.badge, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 0.9.sp, color = slide.accent, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
                    }
                    Text(slide.title, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                    Text(slide.body, fontSize = 13.5.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        slide.chips.forEach { chip ->
                            Surface(
                                modifier = Modifier.weight(1f).height(34.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(chip, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (page > 0) {
                        OutlinedButton(onClick = { page -= 1 }, shape = RoundedCornerShape(14.dp), modifier = Modifier.height(50.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous")
                        }
                    }
                    Button(
                        onClick = { if (page < slides.lastIndex) page += 1 else onFinish() },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = slide.accent, contentColor = Color.White)
                    ) {
                        Text(if (page < slides.lastIndex) "Continue" else "Start Playing", fontSize = 15.sp, fontWeight = FontWeight.Black)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

// ==================== ADAPTIVE HOME HUB (DESKTOP SIDEBAR + MOBILE 5-TAB BAR + KIDS CHILD-LOCK) ====================
@Composable
private fun VaultHomeHubScreen(
    state: TopGamesUiState,
    store: TopGamesStore,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState
) {
    val allCatalogGames = remember { GameCatalog500.uniqueGames }
    val flagship100Games = remember { GameCatalog500.uniqueFlagships }
    val polishedReadyGames = remember { GameCatalog500.polishedReadyGames }
    val totalGames = allCatalogGames.size
    val themeMode = VaultThemeMode.fromId(state.config.themeModeId)
    val botSkill = BotSkillLevel.fromId(state.config.botSkillId)
    val isKidsLocked = state.config.kidsSafeModeEnabled
    var searchQuery by remember { mutableStateOf("") }
    var discoveryFilter by remember { mutableStateOf(QuickDiscoveryFilter.POLISHED_READY) }
    var mobileCategoryFilter by remember { mutableStateOf<GameCategory?>(null) }
    var sortOrder by remember { mutableStateOf(VaultSortOrder.FEATURED) }
    var showParentExitDialog by remember { mutableStateOf(false) }
    var showChipBankDialog by remember { mutableStateOf(false) }

    val dailyGames = remember(state.config.lastPlayedEpochDay) { store.todaysDailyLineup() }
    val activeHeroGame = remember(discoveryFilter, state.config.recentGameIds, polishedReadyGames) {
        if (discoveryFilter == QuickDiscoveryFilter.POLISHED_READY) {
            val recentPolished = state.config.recentGameIds
                .firstOrNull { id -> polishedReadyGames.any { it.id == id } }
                ?.let { id -> polishedReadyGames.firstOrNull { it.id == id } }
            recentPolished ?: polishedReadyGames.firstOrNull() ?: GameCatalog500.uniqueGames.first()
        } else {
            store.recentAndTopStudioHits(limit = 1).firstOrNull() ?: GameCatalog500.uniqueGames.first()
        }
    }
    val filteredGames = remember(
        state.activeTab,
        searchQuery,
        discoveryFilter,
        mobileCategoryFilter,
        sortOrder,
        isKidsLocked,
        state.config.favoriteGameIds,
        state.config.statsByGame,
        activeHeroGame
    ) {
        val baseList = if (isKidsLocked) {
            GameCatalog500.uniqueKidsSafeGames
        } else {
            val q = searchQuery.trim()
            if (q.isNotEmpty()) {
                allCatalogGames.filter {
                    it.title.contains(q, ignoreCase = true) ||
                        it.subtitle.contains(q, ignoreCase = true) ||
                        it.category.label.contains(q, ignoreCase = true) ||
                        it.badge.contains(q, ignoreCase = true)
                }
            } else {
                when (state.activeTab) {
                    VaultTab.HOME -> {
                        if (mobileCategoryFilter != null) {
                            val scope = when (discoveryFilter) {
                                QuickDiscoveryFilter.ALL -> allCatalogGames
                                QuickDiscoveryFilter.POLISHED_READY -> polishedReadyGames
                                else -> flagship100Games
                            }
                            scope.filter { it.category == mobileCategoryFilter!! }
                        } else {
                            when (discoveryFilter) {
                                QuickDiscoveryFilter.POLISHED_READY -> polishedReadyGames
                                QuickDiscoveryFilter.FLAGSHIPS_100 -> flagship100Games
                                QuickDiscoveryFilter.ALL -> allCatalogGames
                                QuickDiscoveryFilter.QUICK_2MIN -> flagship100Games.filter { it.isQuick2Min }
                                QuickDiscoveryFilter.TWO_PLAYER -> flagship100Games.filter { it.isTwoPlayer }
                                QuickDiscoveryFilter.ANTISTRESS -> flagship100Games.filter { it.category == GameCategory.ANTISTRESS_ZEN }
                                QuickDiscoveryFilter.KIDS_SAFE -> GameCatalog500.uniqueKidsSafeGames
                                QuickDiscoveryFilter.BRAINTEASERS -> flagship100Games.filter { it.isBrainteaser }
                                QuickDiscoveryFilter.FAVORITES -> allCatalogGames.filter { it.id in state.config.favoriteGameIds }
                            }
                        }
                    }
                    else -> GameCatalog500.byTab(state.activeTab)
                }
            }
        }
        val heroId = if (state.activeTab == VaultTab.HOME && searchQuery.isBlank() && mobileCategoryFilter == null && !isKidsLocked &&
            (discoveryFilter == QuickDiscoveryFilter.POLISHED_READY || discoveryFilter == QuickDiscoveryFilter.FLAGSHIPS_100 || discoveryFilter == QuickDiscoveryFilter.ALL)
        ) {
            activeHeroGame.id
        } else null

        val sorted = when (sortOrder) {
            VaultSortOrder.FEATURED -> baseList
            VaultSortOrder.A_TO_Z -> baseList.sortedBy { it.title }
            VaultSortOrder.HIGHEST_LEVEL -> baseList.sortedByDescending { state.config.statsByGame[it.id]?.currentLevel ?: 1 }
            VaultSortOrder.MOST_PLAYED -> baseList.sortedByDescending { state.config.statsByGame[it.id]?.playedCount ?: 0 }
            VaultSortOrder.TWO_PLAYER_FIRST -> baseList.sortedByDescending { if (it.isTwoPlayer) 1 else 0 }
        }
        if (heroId != null) sorted.filterNot { it.id == heroId } else sorted
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val isDesktop = maxWidth >= 840.dp
        val columns = when {
            maxWidth >= 1160.dp -> 4
            maxWidth >= 840.dp -> 3
            maxWidth >= 560.dp -> 3
            else -> 2
        }

        Row(modifier = Modifier.fillMaxSize()) {
            if (isDesktop) {
                DesktopVaultSidebar(
                    state = state,
                    themeMode = themeMode,
                    botSkill = botSkill,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    onSelectTab = {
                        searchQuery = ""
                        discoveryFilter = QuickDiscoveryFilter.POLISHED_READY
                        mobileCategoryFilter = null
                        store.selectTab(it)
                    },
                    onToggleSound = { store.toggleSound() },
                    onCycleTheme = { store.cycleThemeMode() },
                    onOpenSettings = { store.openSettings() },
                    onEnterKidsLock = { store.setKidsSafeMode(true) },
                    onRequestParentExit = { showParentExitDialog = true }
                )
            }

            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                // Top Header Bar
                if (!isDesktop) {
                    Row(
                        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                            Surface(shape = RoundedCornerShape(12.dp), modifier = Modifier.size(38.dp), shadowElevation = 4.dp) {
                                Image(painterResource(Res.drawable.app_icon_vault), "Top Offline Games", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                            Column {
                                Text(
                                    when {
                                        isKidsLocked -> "Kids Safe Mode"
                                        state.activeTab == VaultTab.HOME -> "Top Offline"
                                        else -> state.activeTab.label
                                    },
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    when {
                                        isKidsLocked -> "${filteredGames.size} Safe Games • 0 Ads"
                                        state.activeTab == VaultTab.HOME && searchQuery.isBlank() && mobileCategoryFilter == null && discoveryFilter == QuickDiscoveryFilter.POLISHED_READY ->
                                            "${polishedReadyGames.size} Polished • Ready to Test • ${state.config.dailyStreak}d"
                                        state.activeTab == VaultTab.HOME && searchQuery.isBlank() && mobileCategoryFilter == null && discoveryFilter == QuickDiscoveryFilter.FLAGSHIPS_100 ->
                                            "${flagship100Games.size} Distinct Games • ${state.config.dailyStreak}d"
                                        state.activeTab == VaultTab.HOME && searchQuery.isBlank() && mobileCategoryFilter == null && discoveryFilter == QuickDiscoveryFilter.ALL ->
                                            "${allCatalogGames.size} Games • ${state.config.dailyStreak}d • ${state.config.totalScorePoints} pts"
                                        else -> "${filteredGames.size} Games • ${state.config.dailyStreak}d • ${state.config.totalScorePoints} pts"
                                    },
                                    fontSize = 11.sp,
                                    color = if (isKidsLocked) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (isKidsLocked) {
                            Surface(
                                onClick = { showParentExitDialog = true },
                                shape = CircleShape,
                                color = VaultPalette.Emerald.copy(alpha = 0.16f),
                                border = BorderStroke(1.2.dp, VaultPalette.Emerald.copy(alpha = 0.55f)),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxHeight().padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Rounded.Lock, contentDescription = "Parent Exit", tint = VaultPalette.Emerald, modifier = Modifier.size(15.dp))
                                    Text("Parent Exit", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = VaultPalette.Emerald, maxLines = 1, softWrap = false)
                                }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                SmallCircleIconBtn(
                                    icon = Icons.Rounded.Savings,
                                    desc = "Free Points to Chips Bank",
                                    onClick = { showChipBankDialog = true }
                                )
                                SmallCircleIconBtn(
                                    icon = Icons.Rounded.ChildCare,
                                    desc = "Enable Kids Safe Mode",
                                    onClick = { store.setKidsSafeMode(true) }
                                )
                                SmallCircleIconBtn(
                                    icon = if (state.config.soundEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                                    desc = "Toggle game sound effects",
                                    onClick = { store.toggleSound() }
                                )
                                SmallCircleIconBtn(
                                    icon = Icons.Rounded.Palette,
                                    desc = "Switch theme",
                                    onClick = { store.cycleThemeMode() }
                                )
                                SmallCircleIconBtn(
                                    icon = Icons.Rounded.Tune,
                                    desc = "Settings & AI",
                                    onClick = { store.openSettings() }
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                when {
                                    isKidsLocked -> "Kids Safe Airplane Mode (${filteredGames.size} Games)"
                                    searchQuery.isNotBlank() -> "Search: \"$searchQuery\" (${filteredGames.size})"
                                    else -> state.activeTab.title
                                },
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                if (isKidsLocked) "Calm, ad-free & toddler-safe activities • Adult settings locked behind Parent Math Gate"
                                else "$totalGames Distinct Games • Zero Reskins • AI Opponent (${botSkill.label}) • ${state.config.dailyStreak}-Day Streak",
                                fontSize = 12.5.sp,
                                color = if (isKidsLocked) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isKidsLocked) {
                            Surface(
                                onClick = { showParentExitDialog = true },
                                shape = CircleShape,
                                color = VaultPalette.Emerald.copy(alpha = 0.16f),
                                border = BorderStroke(1.2.dp, VaultPalette.Emerald.copy(alpha = 0.55f)),
                                modifier = Modifier.height(38.dp)
                            ) {
                                Row(
                                    Modifier.fillMaxHeight().padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.Lock, null, tint = VaultPalette.Emerald, modifier = Modifier.size(16.dp))
                                    Text("Kids Mode • Parent Exit", fontSize = 12.sp, fontWeight = FontWeight.Black, color = VaultPalette.Emerald)
                                }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    onClick = { store.setKidsSafeMode(true) },
                                    shape = CircleShape,
                                    color = VaultPalette.Emerald.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, VaultPalette.Emerald.copy(alpha = 0.45f)),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Row(Modifier.fillMaxHeight().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.ChildCare, null, tint = VaultPalette.Emerald, modifier = Modifier.size(16.dp))
                                        Text("Kids Lock", fontSize = 12.sp, fontWeight = FontWeight.Black, color = VaultPalette.Emerald)
                                    }
                                }
                                Surface(
                                    onClick = { store.openGame(GameId.CHESS_BOT) },
                                    shape = CircleShape,
                                    color = VaultPalette.Gold.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.45f)),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Row(Modifier.fillMaxHeight().padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.SmartToy, null, tint = VaultPalette.Gold, modifier = Modifier.size(16.dp))
                                        Text("Play Chess", fontSize = 12.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Row(Modifier.fillMaxHeight().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Icon(Icons.Rounded.LocalFireDepartment, null, tint = VaultPalette.Gold, modifier = Modifier.size(16.dp))
                                        Text("${state.config.totalScorePoints} pts", fontSize = 12.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        }
                    }
                }

                // Main Scrollable Studio Arcade Shelf
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(
                        start = if (isDesktop) 26.dp else 14.dp,
                        end = if (isDesktop) 26.dp else 14.dp,
                        top = 4.dp,
                        bottom = 20.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isKidsLocked) {
                        item(span = { GridItemSpan(columns) }) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = VaultPalette.Emerald.copy(alpha = 0.12f),
                                border = BorderStroke(1.2.dp, VaultPalette.Emerald.copy(alpha = 0.40f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(shape = CircleShape, color = VaultPalette.Emerald.copy(alpha = 0.22f), modifier = Modifier.size(40.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.VerifiedUser, null, tint = VaultPalette.Emerald, modifier = Modifier.size(22.dp))
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Child-Lock Active • Flight Safe", fontSize = 14.sp, fontWeight = FontWeight.Black, color = VaultPalette.Emerald)
                                        Text(
                                            "Showing ${filteredGames.size} calm, kid-safe games & tactile Zen toys. Settings, links & adult menus are locked.",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Mobile Search Bar
                        if (!isDesktop && state.activeTab == VaultTab.HOME) {
                            item(span = { GridItemSpan(columns) }) {
                                CompactSearchInput(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = "Search all $totalGames offline games (Chess, Pool, Ludo…)"
                                )
                            }
                        }

                        // Level Mastery Hero & 2-Way Catalog Scope Bar (Polished Ready | All distinct games)
                        if (state.activeTab == VaultTab.HOME && searchQuery.isBlank()) {
                            item(span = { GridItemSpan(columns) }) {
                                val heroGame = activeHeroGame
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ContinuePlayingHeroBanner(
                                        game = heroGame,
                                        stats = store.statsFor(heroGame),
                                        streak = state.config.dailyStreak,
                                        onPlay = { store.openVaultGame(heroGame) },
                                        onPreview = { store.openVaultGame(heroGame) }
                                    )
                                    if (discoveryFilter != QuickDiscoveryFilter.POLISHED_READY) {
                                        DailyChallengeHeroStrip(
                                            dailyGames = dailyGames,
                                            store = store,
                                            streak = state.config.dailyStreak,
                                            botSkill = botSkill
                                        )
                                    }
                                }
                            }

                            // Clean 2-Way Catalog Scope Bar: "★ Polished (64)" | "All 110 Games" (zero padded clones!)
                            item(span = { GridItemSpan(columns) }) {
                                val isPolished = discoveryFilter == QuickDiscoveryFilter.POLISHED_READY
                                val isAllReal = !isPolished
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Surface(
                                            onClick = {
                                                mobileCategoryFilter = null
                                                discoveryFilter = QuickDiscoveryFilter.POLISHED_READY
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isPolished) VaultPalette.Gold else Color.Transparent,
                                            modifier = Modifier.weight(1.08f).height(36.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    "★ Polished (${polishedReadyGames.size})",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = if (isPolished) Color(0xFF0B0E14) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                        Surface(
                                            onClick = {
                                                mobileCategoryFilter = null
                                                discoveryFilter = QuickDiscoveryFilter.FLAGSHIPS_100
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isAllReal) VaultPalette.Gold else Color.Transparent,
                                            modifier = Modifier.weight(1f).height(36.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    "All $totalGames Games",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = if (isAllReal) Color(0xFF0B0E14) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Sort Pill + Mood Filter Pills + Category Pills (shown when browsing All Games)
                            if (discoveryFilter != QuickDiscoveryFilter.POLISHED_READY) {
                                item(span = { GridItemSpan(columns) }) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FilterChipPill(
                                            label = "⇅ ${sortOrder.label}",
                                            selected = sortOrder != VaultSortOrder.FEATURED
                                        ) {
                                            val allSorts = VaultSortOrder.entries
                                            sortOrder = allSorts[(allSorts.indexOf(sortOrder) + 1) % allSorts.size]
                                        }
                                        QuickDiscoveryFilter.entries
                                            .filter {
                                                it != QuickDiscoveryFilter.POLISHED_READY &&
                                                    it != QuickDiscoveryFilter.FLAGSHIPS_100 &&
                                                    it != QuickDiscoveryFilter.ALL
                                            }
                                            .forEach { pill ->
                                                val isSel = mobileCategoryFilter == null && discoveryFilter == pill
                                                FilterChipPill(pill.label, isSel) {
                                                    mobileCategoryFilter = null
                                                    discoveryFilter = if (discoveryFilter == pill) QuickDiscoveryFilter.FLAGSHIPS_100 else pill
                                                }
                                            }
                                        GameCategory.entries.forEach { cat ->
                                            val scope = if (discoveryFilter == QuickDiscoveryFilter.ALL) allCatalogGames else flagship100Games
                                            val count = scope.count { it.category == cat }
                                            FilterChipPill("${cat.label} ($count)", mobileCategoryFilter == cat) {
                                                mobileCategoryFilter = if (mobileCategoryFilter == cat) null else cat
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (state.activeTab != VaultTab.HOME && searchQuery.isBlank()) {
                            item(span = { GridItemSpan(columns) }) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    VaultSortOrder.entries.forEach { order ->
                                        FilterChipPill("⇅ ${order.label}", sortOrder == order) {
                                            sortOrder = order
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (filteredGames.isEmpty()) {
                        item(span = { GridItemSpan(columns) }) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.StarBorder, null, tint = VaultPalette.Gold, modifier = Modifier.size(30.dp))
                                    Text(
                                        if (discoveryFilter == QuickDiscoveryFilter.FAVORITES) "No Favorites Pinned Yet" else "No Matching Games",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                    Text(
                                        if (discoveryFilter == QuickDiscoveryFilter.FAVORITES) "Tap the ★ star on any game card to pin your go-to flight favorites here."
                                        else "Try clearing your search or switching back to the All Games shelf.",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Button(
                                        onClick = {
                                            searchQuery = ""
                                            discoveryFilter = QuickDiscoveryFilter.FLAGSHIPS_100
                                            mobileCategoryFilter = null
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Show All Games", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else {
                        // Zero-Latency Instant Launch: tapping any poster card opens gameplay immediately (< 150ms)!
                        items(filteredGames, key = { it.id }) { game ->
                            GameVaultPosterCard(
                                game = game,
                                stats = store.statsFor(game),
                                isFavorite = game.id in state.config.favoriteGameIds,
                                onToggleFav = { store.toggleFavoriteGame(game) },
                                onClick = { store.openVaultGame(game) }
                            )
                        }
                    }
                }

                // Mobile Bottom 5-Tab Navigation Dock (Hidden in Kids Safe Child-Lock Mode)
                if (!isDesktop && !isKidsLocked) {
                    MobileVaultBottomBar(
                        activeTab = state.activeTab,
                        onSelect = {
                            searchQuery = ""
                            discoveryFilter = QuickDiscoveryFilter.POLISHED_READY
                            mobileCategoryFilter = null
                            store.selectTab(it)
                        }
                    )
                }
            }
        }

        // Screen 2: 3-Second Studio Game Launch Drawer (Live 2.5D/3D Preview + 3 Rules + Chill/Standard/Master + PLAY CTA)
        state.previewDrawerGame?.let { previewGame ->
            GameLaunchDrawerSheet(
                game = previewGame,
                stats = store.statsFor(previewGame),
                activeBotSkill = botSkill,
                onSelectSkill = { store.setBotSkill(it) },
                onPlay = { store.openVaultGame(previewGame) },
                onDismiss = { store.dismissGamePreview() }
            )
        }

        if (showParentExitDialog) {
            ParentMathGateDialog(
                onDismiss = { showParentExitDialog = false },
                onUnlocked = {
                    showParentExitDialog = false
                    store.setKidsSafeMode(false)
                }
            )
        }

        if (showChipBankDialog) {
            PointsToChipsBankDialog(
                points = state.config.totalScorePoints,
                chips = state.config.casinoChips,
                onConvert100 = { store.convertPointsToChips(100, 500) },
                onConvert500 = { store.convertPointsToChips(500, 3000) },
                onClaimFreeRefill = { store.claimFreeHouseChips(250) },
                onDismiss = { showChipBankDialog = false }
            )
        }
    }
}

@Composable
private fun PointsToChipsBankDialog(
    points: Int,
    chips: Int,
    onConvert100: () -> Unit,
    onConvert500: () -> Unit,
    onClaimFreeRefill: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0E1528),
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = VaultPalette.Gold.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Savings, null, tint = VaultPalette.Gold, modifier = Modifier.size(20.dp))
                    }
                }
                Column {
                    Text("Points → Free Chips Bank", fontSize = 17.sp, fontWeight = FontWeight.Black, color = Color.White)
                    Text("100% Free Virtual Chips • Zero Real Money", fontSize = 11.sp, color = Color(0xFF94A3B8))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF16203A),
                        border = BorderStroke(1.dp, Color(0xFF334155)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("EARNED POINTS", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
                            Text("$points pts", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color(0xFF38BDF8))
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF1F1B0E),
                        border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.45f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("CASINO CHIPS", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = VaultPalette.Gold)
                            Text("£$chips", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color(0xFFFDE047))
                        }
                    }
                }
                Text(
                    "Level up in any offline game to earn Points, then trade them here for Free Casino Chips across Poker, Roulette, Slots, Mines & Blackjack.",
                    fontSize = 12.sp,
                    color = Color(0xFFCBD5E1),
                    lineHeight = 16.sp
                )
                Button(
                    onClick = onConvert100,
                    enabled = points >= 100,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981), contentColor = Color(0xFF042F2E)),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Text("Trade 100 pts → +£500 Free Chips", fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
                Button(
                    onClick = onConvert500,
                    enabled = points >= 500,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF1E1B08)),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Text("Trade 500 pts → +£3,000 Free Chips", fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = onClaimFreeRefill,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.2.dp, Color(0xFF38BDF8).copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Text("Low on Chips? Claim +£250 Free Refill", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF7DD3FC))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", fontWeight = FontWeight.Bold, color = VaultPalette.Gold)
            }
        }
    )
}

@Composable
private fun ContinuePlayingHeroBanner(
    game: VaultGame,
    stats: GameStats,
    streak: Int,
    onPlay: () -> Unit,
    onPreview: () -> Unit
) {
    val dna = remember(game.id) { GameFeelDnaRegistry.dnaFor(game) }
    val accent = Color(game.accentHex)
    Surface(
        onClick = onPlay,
        shape = RoundedCornerShape(22.dp),
        color = VaultPalette.ObsidianSurface,
        border = BorderStroke(1.5.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            VaultPalette.ObsidianSurface,
                            accent.copy(alpha = 0.22f),
                            VaultPalette.Gold.copy(alpha = 0.14f)
                        )
                    )
                )
                .padding(14.dp)
        ) {
            val isWide = maxWidth >= 500.dp
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = VaultPalette.ObsidianBg,
                        border = BorderStroke(1.5.dp, VaultPalette.Gold.copy(alpha = 0.45f)),
                        modifier = Modifier.size(72.dp)
                    ) {
                        VaultGameCardArtwork(game = game, modifier = Modifier.fillMaxSize())
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = RoundedCornerShape(6.dp), color = VaultPalette.Gold) {
                                Text(
                                    "CONTINUE PLAYING",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF0B0E14),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Text(
                                "Lv.${stats.currentLevel} • ${streak}d Streak",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = VaultPalette.Gold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            game.title,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${game.category.label} • ${if (game.isTwoPlayer) "2P Same Screen" else "1P Offline"} • 0 Ads",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
                        Button(
                            onClick = onPlay,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14)),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("PLAY", fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(15.dp),
                            color = VaultPalette.ObsidianBg,
                            border = BorderStroke(1.5.dp, VaultPalette.Gold.copy(alpha = 0.45f)),
                            modifier = Modifier.size(64.dp)
                        ) {
                            VaultGameCardArtwork(game = game, modifier = Modifier.fillMaxSize())
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(shape = RoundedCornerShape(6.dp), color = VaultPalette.Gold) {
                                    Text(
                                        "RESUME",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFF0B0E14),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Text(
                                    "Lv.${stats.currentLevel} • ${streak}d Streak",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = VaultPalette.Gold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                game.title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${game.category.label} • ${if (game.isTwoPlayer) "2P Same Screen" else "1P Offline"} • 0 Ads",
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Button(
                        onClick = onPlay,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14)),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PLAY NOW", fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun GameLaunchDrawerSheet(
    game: VaultGame,
    stats: GameStats,
    activeBotSkill: BotSkillLevel,
    onSelectSkill: (BotSkillLevel) -> Unit,
    onPlay: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = Color(game.accentHex)
    val rules = remember(game.id) {
        game.howToPlay.ifEmpty {
            listOf(
                "Tap, drag, or flick directly on the board to make your move.",
                "Build streaks and climb unlimited offline levels with zero ads."
            )
        }.take(3)
    }
    val difficultyLabels = listOf(
        BotSkillLevel.CASUAL to "Casual",
        BotSkillLevel.CLUB to "Club",
        BotSkillLevel.GRANDMASTER to "Master"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = VaultPalette.ObsidianSurface,
            border = BorderStroke(1.5.dp, VaultPalette.Gold.copy(alpha = 0.45f)),
            shadowElevation = 24.dp,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(44.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.24f))
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = VaultPalette.ObsidianBg,
                    border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().height(132.dp)
                ) {
                    Box(Modifier.fillMaxSize()) {
                        VaultGameCardArtwork(game = game, modifier = Modifier.fillMaxSize())
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xD90B0E14),
                                border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    playerFacingBadge(game),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = VaultPalette.Gold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xD90B0E14),
                                border = BorderStroke(1.dp, VaultPalette.Emerald.copy(alpha = 0.65f))
                            ) {
                                Text(
                                    "Lv.${stats.currentLevel} • Best ${stats.bestScore}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = VaultPalette.Emerald,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Surface(
                            onClick = onDismiss,
                            shape = CircleShape,
                            color = Color(0xCC0B0E14),
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Title & subtitle
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(game.title, fontSize = 21.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(game.subtitle, fontSize = 12.5.sp, color = Color(0xFF94A3B8), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }

                // 3-Second Visual Rules Bullets
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val bulletIcons = listOf(Icons.Rounded.TouchApp, Icons.Rounded.AutoAwesome, Icons.Rounded.GraphicEq)
                    rules.forEachIndexed { idx, step ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = accent.copy(alpha = 0.20f),
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(bulletIcons[idx % bulletIcons.size], null, tint = VaultPalette.Gold, modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(
                                step,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                color = Color(0xFFE2E8F0),
                                modifier = Modifier.weight(1f),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Difficulty Pills (Chill / Standard / Master)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("DIFFICULTY & BOT PACING", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFF94A3B8))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        difficultyLabels.forEach { (skill, label) ->
                            val selected = activeBotSkill == skill
                            Surface(
                                onClick = { onSelectSkill(skill) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) VaultPalette.Gold.copy(alpha = 0.22f) else VaultPalette.ObsidianBg,
                                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) VaultPalette.Gold else VaultPalette.ObsidianOutline),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        label,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (selected) VaultPalette.Gold else Color(0xFFCBD5E1),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                // Prominent Tactile Gold PLAY CTA (>= 52dp)
                Button(
                    onClick = onPlay,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14)),
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PLAY ${game.title.uppercase()}", fontSize = 14.5.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ParentMathGateDialog(
    onDismiss: () -> Unit,
    onUnlocked: () -> Unit
) {
    val pair = remember {
        listOf(7 to 8, 6 to 9, 8 to 7, 9 to 6, 7 to 9, 8 to 8).random()
    }
    val expected = pair.first * pair.second
    var input by remember { mutableStateOf("") }
    var wrongAttempt by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.LockOpen, null, tint = VaultPalette.Emerald, modifier = Modifier.size(22.dp))
                Text("Parent Exit Gate", fontSize = 17.sp, fontWeight = FontWeight.Black)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Solve this quick math check to exit Kids Safe Mode:",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.5.dp, if (wrongAttempt) VaultPalette.Coral else VaultPalette.Emerald.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "${pair.first} × ${pair.second} = ${input.ifEmpty { "?" }}",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (wrongAttempt) {
                            Text("Try again — check the answer", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = VaultPalette.Coral)
                        }
                    }
                }
                // Touch-friendly 0-9 keypad so parents can unlock effortlessly on phone, tablet, or desktop
                val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("C", "0", "⌫"))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    rows.forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { key ->
                                Surface(
                                    onClick = {
                                        wrongAttempt = false
                                        when (key) {
                                            "C" -> input = ""
                                            "⌫" -> if (input.isNotEmpty()) input = input.dropLast(1)
                                            else -> if (input.length < 3) input += key
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.weight(1f).height(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(key, fontSize = 15.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Stay Locked", fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (input.toIntOrNull() == expected) {
                        onUnlocked()
                    } else {
                        wrongAttempt = true
                        input = ""
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Emerald, contentColor = Color.White)
            ) {
                Text("Unlock", fontWeight = FontWeight.Black)
            }
        }
    )
}

@Composable
private fun DesktopVaultSidebar(
    state: TopGamesUiState,
    themeMode: VaultThemeMode,
    botSkill: BotSkillLevel,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onSelectTab: (VaultTab) -> Unit,
    onToggleSound: () -> Unit,
    onCycleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    onEnterKidsLock: () -> Unit,
    onRequestParentExit: () -> Unit
) {
    val totalGames = GameCatalog500.uniqueGames.size
    val isKidsLocked = state.config.kidsSafeModeEnabled

    Row(modifier = Modifier.width(256.dp).fillMaxHeight()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 14.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(shape = RoundedCornerShape(13.dp), modifier = Modifier.size(40.dp), shadowElevation = 4.dp) {
                        Image(painterResource(Res.drawable.app_icon_vault), "Top Offline Games", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                    Column {
                        Text(if (isKidsLocked) "Kids Safe" else "Top Offline", fontSize = 16.5.sp, fontWeight = FontWeight.Black)
                        Text(
                            if (isKidsLocked) "Child-Lock • 0 Ads" else "$totalGames Games • 0 Ads",
                            fontSize = 11.sp,
                            color = if (isKidsLocked) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isKidsLocked) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = VaultPalette.Emerald.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, VaultPalette.Emerald.copy(alpha = 0.42f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Lock, null, tint = VaultPalette.Emerald, modifier = Modifier.size(16.dp))
                                Text("Kids Mode Active", fontSize = 13.sp, fontWeight = FontWeight.Black, color = VaultPalette.Emerald)
                            }
                            Text(
                                "Only calm, kid-safe puzzles and Zen relaxation toys are visible.",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    CompactSearchInput(value = searchQuery, onValueChange = onSearchChange, placeholder = "Search $totalGames games…")

                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        VaultTab.entries.forEachIndexed { idx, tab ->
                            val selected = state.activeTab == tab && searchQuery.isBlank()
                            val icon = when (tab) {
                                VaultTab.HOME -> Icons.Rounded.Home
                                VaultTab.DAILY -> Icons.Rounded.Bolt
                                VaultTab.ACTION -> Icons.Rounded.RocketLaunch
                                VaultTab.BOARD -> Icons.Rounded.SmartToy
                                VaultTab.LOGIC -> Icons.Rounded.GridOn
                                VaultTab.WORDS -> Icons.Rounded.Spellcheck
                                VaultTab.ARCADE -> Icons.Rounded.Style
                                VaultTab.PARTY -> Icons.Rounded.SportsEsports
                                VaultTab.BRAIN -> Icons.Rounded.Psychology
                                VaultTab.ZEN -> Icons.Rounded.Spa
                            }
                            val count = GameCatalog500.byTab(tab).size
                            val shortcut = if (idx == 9) "⌘0" else "⌘${idx + 1}"
                            Surface(
                                onClick = { onSelectTab(tab) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                modifier = Modifier.fillMaxWidth().height(36.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                        Icon(icon, null, tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                                        Text(
                                            tab.label,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        "$count  $shortcut",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) Color.White.copy(alpha = 0.80f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isKidsLocked) {
                    Button(
                        onClick = onRequestParentExit,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Emerald, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(40.dp)
                    ) {
                        Icon(Icons.Rounded.LockOpen, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Parent Exit", fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = VaultPalette.Gold.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.32f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.SmartToy, null, tint = VaultPalette.Gold, modifier = Modifier.size(17.dp))
                            Column {
                                Text("AI Opponent: ${botSkill.label}", fontSize = 12.sp, fontWeight = FontWeight.Black)
                                Text("${botSkill.eloTag} • Offline AI", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val audioOn = state.config.soundEnabled
                        OutlinedButton(
                            onClick = onToggleSound,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(36.dp)
                        ) {
                            Icon(if (audioOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (audioOn) "SFX On" else "Muted", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onCycleTheme,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(36.dp)
                        ) {
                            Icon(Icons.Rounded.Palette, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(themeMode.label.substringBefore(" "), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onEnterKidsLock,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(36.dp)
                        ) {
                            Icon(Icons.Rounded.ChildCare, null, tint = VaultPalette.Emerald, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Kids Lock", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(36.dp)
                        ) {
                            Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Settings", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun DailyChallengeHeroStrip(
    dailyGames: List<GameId>,
    store: TopGamesStore,
    streak: Int,
    botSkill: BotSkillLevel
) {
    val cfg = store.state.value.config
    val totalWins = cfg.statsByGame.values.sumOf { it.winsCount }
    val totalLevels = cfg.statsByGame.values.sumOf { (it.currentLevel - 1).coerceAtLeast(0) }
    val playerLevel = 1 + (cfg.totalScorePoints / 300) + (totalWins / 2)
    val xpInLevel = cfg.totalScorePoints % 300
    val xpProgress = (xpInLevel / 300f).coerceIn(0.06f, 1f)
    val masteryRank = when {
        playerLevel >= 20 -> "Grandmaster"
        playerLevel >= 10 -> "Tactician"
        playerLevel >= 5 -> "Challenger"
        else -> "Vault Explorer"
    }
    val recentSet = cfg.recentGameIds.toSet()
    val studioHits = remember(cfg.recentGameIds, cfg.statsByGame) {
        store.recentAndTopStudioHits(limit = 10)
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, VaultPalette.Gold.copy(alpha = 0.34f)),
        shadowElevation = 5.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { store.openTrophyVault() },
                        shape = RoundedCornerShape(14.dp),
                        color = VaultPalette.Gold.copy(alpha = 0.20f),
                        border = BorderStroke(1.5.dp, VaultPalette.Gold.copy(alpha = 0.65f)),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("LV", fontSize = 8.5.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                            Text("$playerLevel", fontSize = 16.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(masteryRank, fontSize = 15.5.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "$totalWins Wins • $totalLevels Cleared • AI ${botSkill.label}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    onClick = { store.openTrophyVault() },
                    shape = CircleShape,
                    color = VaultPalette.Emerald.copy(alpha = 0.18f),
                    modifier = Modifier.height(26.dp)
                ) {
                    Box(Modifier.fillMaxHeight().padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                        Text("★ TROPHIES", fontSize = 9.5.sp, fontWeight = FontWeight.Black, color = VaultPalette.Emerald, maxLines = 1, softWrap = false)
                    }
                }
            }

            // Smooth Level XP Progress Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(xpProgress)
                            .clip(CircleShape)
                            .background(VaultPalette.Gold)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (recentSet.isNotEmpty()) "★ Recent Plays & Top Studio Hits" else "★ Top Studio Hits • Pick & Play",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                        color = VaultPalette.Gold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${300 - xpInLevel} XP to Lv.${playerLevel + 1}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Dynamic Recent Plays & Top Studio Hits Quick-Launch Row
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (if (studioHits.size > 1) studioHits.drop(1) else studioHits).forEach { g ->
                    val gs = store.statsFor(g)
                    val acc = Color(g.accentHex)
                    val isRecent = g.id in recentSet
                    Surface(
                        onClick = { store.openVaultGame(g) },
                        shape = RoundedCornerShape(14.dp),
                        color = acc.copy(alpha = if (isRecent) 0.22f else 0.13f),
                        border = BorderStroke(if (isRecent) 1.5.dp else 1.dp, if (isRecent) VaultPalette.Gold else acc.copy(alpha = 0.38f)),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxHeight().padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isRecent) {
                                Surface(shape = CircleShape, color = VaultPalette.Gold) {
                                    Text("RECENT", fontSize = 8.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A), modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                }
                            }
                            Text(g.title, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            Surface(shape = CircleShape, color = acc.copy(alpha = 0.24f)) {
                                Text("Lv.${gs.currentLevel}", fontSize = 9.5.sp, fontWeight = FontWeight.Black, color = acc, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun playerFacingBadge(game: VaultGame): String = when {
    game.isKidsSafe -> "Kids Safe"
    game.isTwoPlayer -> "2P Pass"
    game.supportsThinkingBot -> "vs AI"
    game.isQuick2Min -> "Quick 2-Min"
    game.category == GameCategory.ANTISTRESS_ZEN -> "Calm Zen"
    game.category == GameCategory.CARDS_ARCADE -> "Card Table"
    game.category == GameCategory.LOGIC_GRID -> "Logic Vault"
    game.category == GameCategory.WORD_CIPHER -> "Word Club"
    else -> "1P Classic"
}

private fun playsLikeLabel(game: VaultGame): String? = when (game.id) {
    GameId.GEM_CRUSH.id -> "Plays like Candy Crush"
    GameId.BLOCK_CLEAR.id -> "Plays like Block Blast!"
    GameId.FIVE_LETTER_GUESS.id -> "Plays like Wordle"
    GameId.WORD_LINKS_4X4.id -> "Plays like Connections"
    "color_match_4p_classic" -> "Plays like UNO"
    PlayStoreExpansion1000.ID_THREE_TILES -> "Plays like Triple Tile"
    PlayStoreExpansion1000.ID_ROYAL_KINGDOM -> "Plays like Royal Match"
    PlayStoreExpansion1000.ID_TOWNSHIP_FARM -> "Plays like Township"
    PlayStoreExpansion1000.ID_HOTEL_TYCOON -> "Plays like Perfect Hotel"
    PlayStoreExpansion1000.ID_HILL_CLIMB -> "Plays like Hill Climb"
    PlayStoreExpansion1000.ID_CROSSWALK -> "Plays like Crossy Road"
    PlayStoreExpansion1000.ID_CROWD_GATE -> "Plays like Mob Control"
    "neon_cube_jump" -> "Plays like Geometry Dash"
    PlayStoreExpansion1000.ID_METRO_SURFER -> "Plays like Subway Surfers"
    PlayStoreExpansion1000.ID_GARDEN_DEFENSE -> "Plays like PvZ"
    PlayStoreExpansion1000.ID_SLINGSHOT -> "Plays like Angry Birds"
    PlayStoreExpansion1000.ID_BRAIN_RIDDLES -> "Plays like Brain Test"
    PlayStoreExpansion1000.ID_PIANO_TILES -> "Plays like Magic Tiles"
    GameId.POOL_8_BALL.id -> "Plays like 8 Ball Pool"
    GameId.FOUR_IN_ROW_BOT.id -> "Plays like Connect 4"
    GameId.NAVAL_GRID.id -> "Plays like Battleship"
    GameId.YATZY_DICE.id -> "Plays like Yahtzee"
    else -> if (game.variantTag == "TILE_RUMMY") "Plays like Rummikub" else null
}

@Composable
private fun GameVaultPosterCard(
    game: VaultGame,
    stats: GameStats,
    isFavorite: Boolean,
    onToggleFav: () -> Unit,
    onClick: () -> Unit
) {
    val accent = Color(game.accentHex)
    val playsLike = remember(game.id) { playsLikeLabel(game) }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(13.dp))
            ) {
                VaultGameCardArtwork(game = game, modifier = Modifier.fillMaxSize())
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0F172A).copy(alpha = 0.80f),
                        modifier = Modifier.weight(1f, fill = false).height(21.dp)
                    ) {
                        Box(Modifier.fillMaxHeight().padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                            Text(
                                playerFacingBadge(game),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        onClick = onToggleFav,
                        shape = CircleShape,
                        color = Color(0xFF0F172A).copy(alpha = 0.72f),
                        modifier = Modifier.size(25.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = "Favorite ${game.title}",
                                tint = if (isFavorite) VaultPalette.Gold else Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                if (playsLike != null) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0B101D).copy(alpha = 0.86f),
                        border = BorderStroke(0.7.dp, VaultPalette.Gold.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            playsLike,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFDE68A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 11.dp, end = 11.dp, top = 4.dp, bottom = 11.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    game.title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    game.subtitle,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (stats.bestScore > 0) "Lv.${stats.currentLevel} • Best ${stats.bestScore}"
                        else "Lv.${stats.currentLevel} • ${game.category.label}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = accent.copy(alpha = 0.16f),
                        modifier = Modifier.size(26.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play ${game.title}", tint = accent, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileVaultBottomBar(activeTab: VaultTab, onSelect: (VaultTab) -> Unit) {
    val mobileTabs = listOf(VaultTab.HOME, VaultTab.ACTION, VaultTab.BOARD, VaultTab.LOGIC, VaultTab.ZEN)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                mobileTabs.forEach { tab ->
                    val selected = activeTab == tab ||
                        (tab == VaultTab.HOME && (activeTab == VaultTab.DAILY || activeTab == VaultTab.WORDS || activeTab == VaultTab.ARCADE || activeTab == VaultTab.PARTY || activeTab == VaultTab.BRAIN))
                    val icon = when (tab) {
                        VaultTab.HOME -> Icons.Rounded.Home
                        VaultTab.ACTION -> Icons.Rounded.RocketLaunch
                        VaultTab.BOARD -> Icons.Rounded.SmartToy
                        VaultTab.LOGIC -> Icons.Rounded.GridOn
                        else -> Icons.Rounded.Spa
                    }
                    val shortLbl = when (tab) {
                        VaultTab.HOME -> "Home"
                        VaultTab.ACTION -> "Arcade"
                        VaultTab.BOARD -> "Board"
                        VaultTab.LOGIC -> "Logic"
                        else -> "Zen"
                    }
                    Surface(
                        onClick = { onSelect(tab) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(icon, shortLbl, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Text(shortLbl, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

// ==================== ELEVATED DESKTOP STUDIO GAME HOST ====================
@Composable
private fun VaultGameHostScreen(state: TopGamesUiState, store: TopGamesStore) {
    val game = state.activeVaultGame
    var showHowToPlay by remember(game.id) { mutableStateOf(false) }
    val stats = store.statsFor(game)
    val themeMode = VaultThemeMode.fromId(state.config.themeModeId)
    val botSkill = BotSkillLevel.fromId(state.config.botSkillId)
    val world = remember(game.id) { resolveConsoleWorld(game) }
    val dna = state.activeGameFeelDNA

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isDesktopStage = maxWidth >= 820.dp

        // Layer 1 + Layer 3A: Dynamic Physical Surface Material (Wood, Casino Felt, Neon Glass, Cream/Charcoal Paper) + Micro-Drama Tension Pulse!
        GameFeelSurfaceStage(dna = dna, tensionLevel = state.tensionLevel) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Bespoke Gaming-Console Top Stage Chrome (custom-styled per game world!)
                val displayedStats = if (state.activeOutcome?.kind == OutcomeKind.WIN) {
                    stats.copy(currentLevel = state.activeOutcome.levelCleared.coerceAtLeast(1))
                } else stats
                ConsoleTopStageBar(
                    game = game,
                    world = world,
                    stats = displayedStats,
                    botSkill = botSkill,
                    musicEnabled = state.config.soundEnabled,
                    bgmEnabled = state.config.musicEnabled,
                    isDesktopStage = isDesktopStage,
                    onBack = { store.openHome() },
                    onCycleBot = {
                        val all = BotSkillLevel.entries
                        store.setBotSkill(all[(all.indexOf(botSkill) + 1) % all.size])
                    },
                    onOpenRules = { showHowToPlay = true },
                    onToggleMusic = { store.toggleSound() },
                    onToggleBgm = { store.toggleMusic() },
                    onCycleTheme = { store.cycleThemeMode() }
                )

                // Elevated Console Stage (ALL games inherit Unity-level 120fps Juice, AGSL Lighting & 4-Layer GameFeelDNA!)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .navigationBarsPadding()
                        .padding(horizontal = if (isDesktopStage) 24.dp else 0.dp, vertical = if (isDesktopStage) 14.dp else 0.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val content: @Composable () -> Unit = {
                        GlobalUnityGameJuiceWrapper(game = game, store = store) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                key(game.id, state.gameSessionKey) {
                                    RenderVaultGame(game = game, state = state, store = store)
                                }
                            }
                        }
                    }
                    if (isDesktopStage) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = Color.Black.copy(alpha = 0.22f),
                            border = BorderStroke(1.5.dp, world.chromeBorder.copy(alpha = 0.45f)),
                            shadowElevation = 10.dp,
                            modifier = Modifier.widthIn(max = 980.dp).fillMaxSize()
                        ) {
                            content()
                        }
                    } else {
                        content()
                    }
                }
            }
        }

        state.activeOutcome?.let { outcome ->
            StudioVictoryPopup(
                game = game,
                dna = dna,
                outcome = outcome,
                streakDays = state.config.dailyStreak,
                onPlayAgain = { store.replayActiveGame(game) },
                onNextLevel = { store.advanceToNextLevel(game) },
                onChallenge = { store.challengeFriendSeed(game) },
                onDismiss = { store.clearOutcome() },
                onGoHome = { store.clearOutcome(); store.openHome() },
                onStarChime = { idx -> store.playCandyCascade(idx) }
            )
        }

        if (showHowToPlay) {
            AlertDialog(
                onDismissRequest = { showHowToPlay = false },
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.HelpOutline, null, tint = VaultPalette.Gold, modifier = Modifier.size(22.dp))
                        Text("How to Play ${game.title}", fontSize = 17.sp, fontWeight = FontWeight.Black)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = VaultPalette.Emerald.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, VaultPalette.Emerald.copy(alpha = 0.4f))
                        ) {
                            Text(
                                "${game.category.label} • ${playerFacingBadge(game)} • Unlimited Offline Levels",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = VaultPalette.Emerald,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        game.howToPlay.forEachIndexed { idx, step ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), modifier = Modifier.size(22.dp)) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("${idx + 1}", fontSize = 11.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Text(step, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { showHowToPlay = false },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text("Got It!", fontSize = 13.sp, fontWeight = FontWeight.Black)
                    }
                }
            )
        }
    }
}

@Composable
private fun OutcomeCelebrationOverlay(
    outcome: GameOutcomeBanner,
    streakDays: Int = 1,
    onPlayAgain: () -> Unit = {},
    onNextLevel: () -> Unit = {},
    onChallenge: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val progress = remember(outcome.id) { androidx.compose.animation.core.Animatable(0f) }
    val sheetReveal = remember(outcome.id) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(outcome.id) {
        progress.snapTo(0f)
        sheetReveal.snapTo(0f)
        // Stage 1 (0.0s - 0.45s): Let in-world table celebration breathe unobstructed
        progress.animateTo(0.22f, animationSpec = tween(durationMillis = 420, easing = LinearEasing))
        // Stage 2 (0.45s+): Slide up frosted dark-gold Victory Sheet while confetti continues
        sheetReveal.animateTo(1f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f))
        progress.animateTo(1f, animationSpec = tween(durationMillis = 2200, easing = FastOutSlowInEasing))
        if (outcome.kind != OutcomeKind.WIN) {
            delay(2000L)
            onDismiss()
        }
    }

    data class Particle(
        val originSide: Int,
        val vx: Float,
        val vy: Float,
        val sizePx: Float,
        val color: Color,
        val spinSpeed: Float,
        val xRand: Float
    )

    val particles = remember(outcome.id) {
        val rng = kotlin.random.Random(outcome.id.toInt() * 79 + 13)
        val confettiColors = listOf(
            VaultPalette.Gold, VaultPalette.Emerald, VaultPalette.Pink,
            VaultPalette.Sky, VaultPalette.Indigo, VaultPalette.Violet, Color.White
        )
        List(72) { idx ->
            val side = idx % 2
            val angleSpread = rng.nextFloat() * 0.72f + 0.14f
            val vx = if (side == 0) angleSpread * 0.85f else -angleSpread * 0.85f
            val vy = -(1.15f + rng.nextFloat() * 0.85f)
            Particle(
                originSide = side,
                vx = vx,
                vy = vy,
                sizePx = 6f + rng.nextFloat() * 8f,
                color = if (outcome.kind == OutcomeKind.WIN) confettiColors[idx % confettiColors.size]
                else if (outcome.kind == OutcomeKind.LOSS) Color(0xFF60A5FA).copy(alpha = 0.55f + rng.nextFloat() * 0.35f)
                else VaultPalette.Gold.copy(alpha = 0.45f),
                spinSpeed = (rng.nextFloat() - 0.5f) * 14f,
                xRand = rng.nextFloat()
            )
        }
    }

    val t = progress.value
    // Ensure static single-frame screenshot tests show the Victory Card clearly too
    val reveal = if (t == 0f) 1f else sheetReveal.value.coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (outcome.kind == OutcomeKind.WIN) 0.42f * reveal + 0.12f else 0.28f))
    ) {
        // Stage 1: Genre-Tailored In-World Table Celebration (Card Cascade, Crown Drop, Neon Burst, Tile Wave, Golden Confetti)
        if (outcome.kind == OutcomeKind.WIN) {
            SignatureWinCelebrationCanvas(
                celebration = outcome.winCelebration,
                progress = t.coerceAtLeast(0.12f),
                seed = outcome.id
            )
        } else if (outcome.kind == OutcomeKind.LOSS) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val fadeOut = if (t > 0.78f) ((1f - t) / 0.22f).coerceIn(0f, 1f) else 1f
                particles.take(42).forEachIndexed { i, p ->
                    val rx = p.xRand * w
                    val yPhase = ((i * 43 + 17) % 89) / 89f
                    val ry = ((yPhase + t * (1.15f + (i % 3) * 0.25f)) % 1.15f) * h - 30f
                    drawLine(
                        color = p.color.copy(alpha = fadeOut * 0.72f),
                        start = androidx.compose.ui.geometry.Offset(rx, ry),
                        end = androidx.compose.ui.geometry.Offset(rx - 4f, ry + 20f),
                        strokeWidth = 3f,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                }
            }
        }

        val accent = when (outcome.kind) {
            OutcomeKind.WIN -> VaultPalette.Gold
            OutcomeKind.LOSS -> VaultPalette.Coral
            OutcomeKind.DRAW -> VaultPalette.Sky
        }

        // Stage 2: Frosted Dark-Gold Victory Sheet (Sequential 3-Star Pop + Next Level -> + Replay + Challenge)
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = VaultPalette.ObsidianSurface.copy(alpha = 0.94f),
            border = BorderStroke(1.8.dp, accent),
            shadowElevation = 22.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 52.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = reveal
                    translationY = (1f - reveal) * 140f
                }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (outcome.kind == OutcomeKind.WIN) {
                    // Sequential 3-Star Gold Rating Burst (120ms staggered pop)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(30.dp, 42.dp, 30.dp).forEachIndexed { starIdx, sz ->
                            val starProgress = ((reveal * 1.35f) - starIdx * 0.16f).coerceIn(0f, 1f)
                            val pop = 0.55f + 0.45f * starProgress
                            Icon(
                                Icons.Rounded.Star,
                                contentDescription = "Star ${starIdx + 1}",
                                tint = VaultPalette.Gold,
                                modifier = Modifier
                                    .size(sz)
                                    .graphicsLayer { scaleX = pop; scaleY = pop }
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        outcome.title,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                    Surface(
                        shape = CircleShape,
                        color = accent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
                    ) {
                        Text(
                            "${outcome.subtitle} • ${streakDays}d Streak",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (outcome.kind == OutcomeKind.WIN) VaultPalette.Gold else Color(0xFFCBD5E1),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                // Thumb-Friendly Momentum Bar: Next Level -> (Primary Gold) + Replay + Challenge Seed
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onPlayAgain,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, VaultPalette.ObsidianOutline),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.weight(0.95f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Replay, null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Replay", fontSize = 12.5.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = if (outcome.kind == OutcomeKind.WIN) onNextLevel else onPlayAgain,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.weight(1.35f).height(48.dp)
                    ) {
                        Text(
                            if (outcome.kind == OutcomeKind.WIN) "Next Level" else "Try Again",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(17.dp))
                    }
                    Surface(
                        onClick = onChallenge,
                        shape = RoundedCornerShape(14.dp),
                        color = VaultPalette.ObsidianSurfaceAlt,
                        border = BorderStroke(1.2.dp, VaultPalette.Gold.copy(alpha = 0.45f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Share, contentDescription = "Challenge Friend", tint = VaultPalette.Gold, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultSettingsScreen(state: TopGamesUiState, store: TopGamesStore) {
    val activeTheme = VaultThemeMode.fromId(state.config.themeModeId)
    val activeBot = BotSkillLevel.fromId(state.config.botSkillId)
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = { store.openHome() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to home")
            }
            Text("Settings & AI Opponent", fontSize = 18.sp, fontWeight = FontWeight.Black)
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("AI Opponent Strength (Chess, Checkers, Reversi, Connect-4)", fontSize = 14.5.sp, fontWeight = FontWeight.Black)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BotSkillLevel.entries.forEach { skill ->
                            val sel = skill == activeBot
                            Surface(
                                onClick = { store.setBotSkill(skill) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (sel) VaultPalette.Gold.copy(alpha = 0.18f) else MaterialTheme.colorScheme.background,
                                border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) VaultPalette.Gold else MaterialTheme.colorScheme.outline),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(Modifier.padding(vertical = 12.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(skill.label, fontSize = 13.5.sp, fontWeight = FontWeight.Black, color = if (sel) VaultPalette.Gold else MaterialTheme.colorScheme.onSurface)
                                    Text(skill.eloTag, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Visual Studio Theme", fontSize = 14.5.sp, fontWeight = FontWeight.Black)
                    VaultThemeMode.entries.forEach { mode ->
                        val sel = mode == activeTheme
                        Surface(
                            onClick = { store.setThemeMode(mode) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
                            border = BorderStroke(if (sel) 1.8.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(mode.label, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                    Text(mode.subtitle, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (sel) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Audio, Privacy & Vault Pass", fontSize = 14.5.sp, fontWeight = FontWeight.Black)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Game Sound Effects (SFX)", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                            Text("Ball clacks, pocket drops, card snaps & wood moves (Home Hub stays silent)", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = state.config.soundEnabled, onCheckedChange = { store.toggleSound() })
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Background Music (Optional)", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                            Text("Soft per-game lounge music — OFF by default & stops automatically when minimized", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = state.config.musicEnabled, onCheckedChange = { store.toggleMusic() })
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Kids Safe Child-Lock Mode", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                            Text("Show only calm kid-safe & Zen games behind a Parent Math Exit Gate", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = state.config.kidsSafeModeEnabled,
                            onCheckedChange = { enabled ->
                                store.setKidsSafeMode(enabled)
                                if (enabled) store.openHome()
                            }
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Zero Internet Permission Verified", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = VaultPalette.Emerald)
                            Text("No ads, no trackers, no accounts — ever.", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.VerifiedUser, null, tint = VaultPalette.Emerald)
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultTrophyAndSkinScreen(state: TopGamesUiState, store: TopGamesStore) {
    val activeTheme = VaultThemeMode.fromId(state.config.themeModeId)
    val totalWins = state.config.statsByGame.values.sumOf { it.winsCount }
    val totalPlayed = state.config.statsByGame.values.sumOf { it.playedCount }
    var timeSec by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(32L)
            timeSec += 0.032f
        }
    }

    data class OfflineTrophy(val title: String, val subtitle: String, val unlocked: Boolean, val accent: Color)
    val trophies = listOf(
        OfflineTrophy("First Victory", "Win any offline match", totalWins >= 1, VaultPalette.Gold),
        OfflineTrophy("Flight Marathon", "Play 5 different games", totalPlayed >= 5, Color(0xFF38BDF8)),
        OfflineTrophy("Tabletop Tactician", "Earn 500+ Vault XP", state.config.totalScorePoints >= 500, Color(0xFFA855F7)),
        OfflineTrophy("Zero-Wi-Fi Pioneer", "100% Airplane-Mode Certified", true, VaultPalette.Emerald)
    )

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                IconButton(onClick = { store.openHome() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    "Trophy & Skin Vault",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                onClick = { store.openPaywall() },
                shape = CircleShape,
                color = VaultPalette.Gold.copy(alpha = 0.2f),
                border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.6f))
            ) {
                Text(
                    "Pro ${TopGamesStore.LIFETIME_PRICE}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = VaultPalette.Gold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Holographic Offline Trophies", fontSize = 14.sp, fontWeight = FontWeight.Black)
            trophies.forEach { t ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.4.dp, if (t.unlocked) t.accent.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (t.unlocked) Modifier.agslHolographicFoil(timeSec, 0.26f) else Modifier)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                if (t.unlocked) Icons.Rounded.EmojiEvents else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (t.unlocked) t.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(26.dp)
                            )
                            Column {
                                Text(t.title, fontSize = 14.sp, fontWeight = FontWeight.Black)
                                Text(t.subtitle, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (t.unlocked) t.accent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                if (t.unlocked) "EARNED" else "LOCKED",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Black,
                                color = if (t.unlocked) t.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text("Tabletop & Studio Skins", fontSize = 14.sp, fontWeight = FontWeight.Black)
            VaultThemeMode.entries.forEach { mode ->
                val sel = mode == activeTheme
                Surface(
                    onClick = { store.setThemeMode(mode); store.playCardSlide() },
                    shape = RoundedCornerShape(16.dp),
                    color = if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(if (sel) 1.8.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(mode.label, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(mode.subtitle, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (sel) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultPaywallScreen(state: TopGamesUiState, store: TopGamesStore) {
    val totalGames = GameCatalog500.distinctGameCount
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { store.openHome() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Top Offline Games Pro", fontSize = 17.sp, fontWeight = FontWeight.Black)
        }
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(shape = RoundedCornerShape(24.dp), modifier = Modifier.size(88.dp)) {
                Image(painterResource(Res.drawable.app_icon_vault), "Top Offline Games", contentScale = ContentScale.Crop)
            }
            Text("Own All $totalGames Distinct Offline Games", fontSize = 24.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Text(
                "30 complete games are 100% free & ad-free forever. Unlock every one of the $totalGames hand-built, genuinely different games — no reskins, no filler — with one lifetime pass.",
                fontSize = 13.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, VaultPalette.Emerald.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("• $totalGames Distinct Games • Zero Duplicates • Infinite Levels", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Text("• 30 Free Ad-Free Starters + 4-Layer GameFeelDNA & 3D Shaders", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Text("• Zero Ads, Zero Tracking SDKs, Zero Internet Permission", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = VaultPalette.Emerald)
                }
            }
            Button(
                onClick = { store.openHome(); store.showToast("All $totalGames Offline Games Active!") },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Unlock Lifetime • ${TopGamesStore.LIFETIME_PRICE}", fontSize = 15.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
fun CompactSearchInput(value: String, onValueChange: (String) -> Unit, placeholder: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().height(38.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(Icons.Rounded.Search, contentDescription = "Search", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(placeholder, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
        modifier = Modifier.height(34.dp)
    ) {
        Box(Modifier.fillMaxHeight().padding(horizontal = 13.dp), contentAlignment = Alignment.Center) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun SmallCircleIconBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = desc, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
fun VaultStatBar(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { (label, value) ->
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF0E1526).copy(alpha = 0.68f),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.12f))
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 5.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        label.uppercase(),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        color = Color(0xFF94A3B8),
                        maxLines = 1
                    )
                    Text(
                        value,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
