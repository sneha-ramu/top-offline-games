package com.topgames.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Three covers fanned out like cards on a table. */
@Composable
private fun CoverFan(size: Dp, open: Float = 1f) {
    val games = remember { listOf(GameId.CHESS_BOT, GameId.KLONDIKE_SOLITAIRE, GameId.GEM_CRUSH).map(GameCatalog500::fromLegacy) }
    Box(Modifier.size(size * 2.1f, size * 1.35f), contentAlignment = Alignment.Center) {
        games.forEachIndexed { i, g ->
            val side = if (i == 2) 0 else if (i == 0) -1 else 1
            Box(
                Modifier.graphicsLayer { translationX = side * size.toPx() * .50f * open; translationY = if (side == 0) -size.toPx() * .06f else size.toPx() * .05f }
                    .rotate(side * 9f * open).size(size * .82f, size).shadow(8.dp, RoundedCornerShape(size * .16f)).clip(RoundedCornerShape(size * .16f)).background(Look.Cream).padding(size * .04f)
            ) { GameCover(g, Modifier.fillMaxSize().clip(RoundedCornerShape(size * .12f))) }
        }
    }
}

@Composable
internal fun SplashScreen(sky: Sky, autoAdvance: Boolean, onDone: () -> Unit) {
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, spring(dampingRatio = .6f, stiffness = 170f)) }
    LaunchedEffect(autoAdvance) { if (autoAdvance) { delay(1150); onDone() } }
    Column(Modifier.fillMaxSize().drawBehind { drawSky(sky) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CoverFan(170.dp, open.value)
        Spacer(Modifier.height(26.dp))
        Text("Top Offline Games", fontSize = 32.sp, fontWeight = FontWeight.Black, color = sky.onSky)
        Text("No ads. No internet.", fontSize = 17.sp, color = sky.onSky.copy(alpha = .88f))
        Spacer(Modifier.height(70.dp))
    }
}

@Composable
internal fun WelcomeScreen(startAt: Int, onDone: () -> Unit) {
    val pager = rememberPagerState(startAt.coerceIn(0, 2)) { 3 }
    val scope = rememberCoroutineScope()
    val skies = listOf(Sky.MORNING, Sky.DAY, Sky.DUSK)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
            val sky = skies[i]
            Column(
                Modifier.fillMaxSize().drawBehind { drawSky(sky) }.statusBarsPadding().padding(start = 28.dp, end = 28.dp, bottom = 190.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                when (i) {
                    0 -> CoverFan(190.dp)
                    1 -> LookCard(Modifier.width(260.dp)) {
                        GameCover(GameCatalog500.fromLegacy(GameId.GEM_CRUSH), Modifier.fillMaxWidth().height(130.dp))
                        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Bookmark, null, tint = Look.Leaf, modifier = Modifier.size(26.dp)); Spacer(Modifier.width(10.dp))
                            Text("Saved at level 12", fontSize = 18.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    else -> LookCard(Modifier.width(280.dp)) {
                        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            for ((icon, line) in listOf(Icons.Rounded.Block to "No ads", Icons.Rounded.WifiOff to "No internet", Icons.Rounded.PersonOff to "No sign-up")) Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(44.dp).clip(CircleShape).background(Look.Plum), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White) }
                                Spacer(Modifier.width(14.dp)); Text(line, fontSize = 20.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(34.dp))
                Text(
                    listOf("${availableGames().size} games in one place", "Stop whenever you like", "Just the games")[i],
                    fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, color = sky.onSky
                )
                Text(
                    listOf("Puzzles, cards, boards and arcade, for one player or two on the same device.", "Games with a Saved mark wait for you at the exact same move.", "Plays on a plane, on a train, anywhere. The app can't go online at all.")[i],
                    Modifier.padding(top = 10.dp).widthIn(max = 420.dp), fontSize = 17.sp, lineHeight = 24.sp, textAlign = TextAlign.Center, color = sky.onSky.copy(alpha = .90f)
                )
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp).widthIn(max = 420.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) { Box(Modifier.size(if (it == pager.currentPage) 24.dp else 9.dp, 9.dp).clip(CircleShape).background(Look.Cream.copy(alpha = if (it == pager.currentPage) 1f else .6f))) }
            }
            Spacer(Modifier.height(18.dp))
            LookButton(if (pager.currentPage == 2) "Start playing" else "Next", Modifier.fillMaxWidth(), height = 58.dp) {
                if (pager.currentPage == 2) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }
            TextButton(onDone, Modifier.height(48.dp).graphicsLayer { alpha = if (pager.currentPage == 2) 0f else 1f }, enabled = pager.currentPage != 2) { Text("Skip", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White) }
        }
    }
}

/** Shared frame for the quiet pages: sky, a back button, a title and cream cards. */
@Composable
private fun QuietPage(title: String, sky: Sky, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().drawBehind { drawSky(sky) }, contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 620.dp).fillMaxSize().statusBarsPadding()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                LookIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
                Text(title, Modifier.padding(start = 14.dp), fontSize = 26.sp, fontWeight = FontWeight.Black, color = sky.onSky)
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 40.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) = LookCard(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text(title, Modifier.padding(bottom = 6.dp), fontSize = 19.sp, fontWeight = FontWeight.Black); content()
    }
}

@Composable
private fun SwitchLine(icon: ImageVector, label: String, note: String, on: Boolean, onChange: () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).toggleable(on, role = Role.Switch) { onChange() }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Look.Accent, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold); Text(note, fontSize = 14.sp, lineHeight = 19.sp, color = Look.InkSoft)
        }
        Switch(on, null)
    }

@Composable
private fun <T> PickRow(options: List<T>, picked: T, label: (T) -> String, onPick: (T) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(18.dp)).background(Look.CreamDeep).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { o ->
            Surface(onClick = { onPick(o) }, modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(15.dp), color = if (o == picked) Look.Plum else Color.Transparent, contentColor = if (o == picked) Color.White else Look.Ink) {
                Box(contentAlignment = Alignment.Center) { Text(label(o), fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            }
        }
    }

/** Little windows onto every world. The first one means "each game its own". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorldPicker(picked: String, onPick: (String) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
    val across = if (maxWidth > 520.dp) 5 else 3
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = across) {
        for (w in listOf<World?>(null) + World.entries) {
            val id = w?.id ?: "own"; val on = id == picked
            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).selectable(on, role = Role.RadioButton) { onPick(id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(16.dp)).border(if (on) 3.dp else 1.dp, if (on) Look.Accent else Look.CreamDeep, RoundedCornerShape(16.dp))) {
                    if (w != null) WorldStage(remember(w, Look.dark) { Scene(w, Look.dark, 5) }, moving = false) {}
                    else Row(Modifier.fillMaxSize()) { for (m in listOf(World.ISLAND, World.BLOSSOM, World.SPACE)) Box(Modifier.weight(1f)) { WorldStage(remember(m, Look.dark) { Scene(m, Look.dark, 9) }, moving = false) {} } }
                }
                Text(w?.label ?: "Each its own", Modifier.padding(top = 5.dp), fontSize = 13.sp, fontWeight = if (on) FontWeight.Black else FontWeight.Medium, color = if (on) Look.Accent else Look.Ink, maxLines = 1, softWrap = false)
            }
        }
        val gap = (across - (World.entries.size + 1) % across) % across
        repeat(gap) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
internal fun SettingsScreen(state: TopGamesUiState, store: TopGamesStore) {
    val cfg = state.config
    QuietPage("Settings", Sky.now(), store::openHome) {
        Section("Sound") {
            SwitchLine(Icons.Rounded.Vibration, "Vibration", "Feel important moves on supported devices.", cfg.hapticsEnabled, store::toggleHaptics)
            SwitchLine(Icons.Rounded.MusicNote, "Music", exceptions(cfg.musicByGame, cfg.musicEnabled) ?: "For every game. You can also switch it inside one game.", cfg.musicEnabled, store::toggleMusic)
            SwitchLine(Icons.Rounded.GraphicEq, "Sounds", exceptions(cfg.soundByGame, cfg.soundEnabled) ?: "Pops, cards, dice and pieces. Menus are always silent.", cfg.soundEnabled, store::toggleSound)
        }
        Section("The computer plays") { PickRow(BotSkillLevel.entries, BotSkillLevel.fromId(cfg.botSkillId), { it.label }, store::setBotSkill) }
        Section("Light or dark") {
            Text("Auto does what your device does.", fontSize = 14.sp, color = Look.InkSoft)
            PickRow(listOf("auto", "light", "dark"), cfg.brightnessId, { it.replaceFirstChar(Char::uppercase) }, store::setBrightness)
        }
        Section("Worlds") {
            Text("Every game has its own place. Or play them all in your favourite one.", fontSize = 14.sp, lineHeight = 19.sp, color = Look.InkSoft)
            WorldPicker(cfg.worldId, store::setWorld)
            SwitchLine(Icons.Rounded.Visibility, "Reduce motion", "Still previews and backgrounds. Skip win animations.", cfg.reduceMotion, store::toggleReduceMotion)
            if (!cfg.reduceMotion) SwitchLine(Icons.Rounded.AutoAwesome, "Moving worlds", "Petals, snow and fish drift behind the games.", cfg.movingWorlds, store::toggleMovingWorlds)
        }
        Section("Children") {
            var leaving by remember { mutableStateOf(false) }
            SwitchLine(Icons.Rounded.ChildCare, "Kids mode", "Show only games you allow. Set a PIN in Parent controls.", cfg.kidsSafeModeEnabled) {
                if (cfg.kidsSafeModeEnabled) leaving = true else store.setKidsSafeMode(true)
            }
            if (leaving) ParentGate(store, { leaving = false }) { leaving = false; store.setKidsSafeMode(false) }
            var ask by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { ask = true }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Shield, null, tint = Look.Accent, modifier = Modifier.size(24.dp))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text("Parent controls", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Choose which games a child can play in kids mode.", fontSize = 14.sp, lineHeight = 19.sp, color = Look.InkSoft)
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = Look.InkSoft, modifier = Modifier.size(24.dp))
            }
            if (ask) ParentGate(store, { ask = false }, "Open") { ask = false; store.openParentControls() }
        }
        if (SHOW_CASINO_GAMES) Section("Play chips") {
            Text("You have ${grouped(cfg.casinoChips)}. They are only for fun: they can't be bought or cashed in.", fontSize = 15.sp, lineHeight = 21.sp, color = Look.InkSoft)
            LookButton("Add 250 free chips", Modifier.fillMaxWidth().padding(top = 12.dp), quiet = true, height = 48.dp) { store.claimFreeHouseChips(250) }
        }
        Section("Your games") {
            Text("${cfg.statsByGame.values.sumOf { it.winsCount }} wins  ·  ${state.savedGameIds.filterNot { "__options" in it }.distinctBy { it.substringBefore("__") }.size} saved", fontSize = 15.sp, color = Look.InkSoft)
            LookButton("See your trophies", Modifier.fillMaxWidth().padding(top = 12.dp), Icons.Rounded.EmojiEvents, quiet = true, height = 48.dp, onClick = store::openTrophyVault)
        }
        Section("Privacy") { Text("This app has no internet permission, so nothing you do here can leave your device.", fontSize = 15.sp, lineHeight = 21.sp, color = Look.InkSoft) }
    }
}

/** Says so when single games differ from the switch for the whole app. */
private fun exceptions(byGame: Map<String, Boolean>, all: Boolean): String? {
    val names = byGame.filterValues { it != all }.keys.mapNotNull { GameCatalog500.byId(it)?.title }
    return if (names.isEmpty()) null else (if (all) "Off in " else "Still on in ") + names.take(2).joinToString(" and ") + if (names.size > 2) " and ${names.size - 2} more" else ""
}

@Composable
internal fun TrophyScreen(state: TopGamesUiState, store: TopGamesStore) {
    val stats = state.config.statsByGame
    val wins = stats.values.sumOf { it.winsCount }; val tried = stats.count { it.value.playedCount > 0 }; val top = stats.values.maxOfOrNull { it.currentLevel } ?: 1
    QuietPage("Trophies", Sky.now(), store::openHome) {
        val featuredWins = SpotlightIds.count { (stats[it]?.winsCount ?: 0) > 0 }
        Section("Your player profile") {
            Text("$tried games played  ·  $wins wins", fontWeight = FontWeight.Black, fontSize = 18.sp)
            Text("${grouped(state.config.totalScorePoints)} points  ·  Best level $top", color = Look.InkSoft)
            val favourites = availableGames().filter { (stats[it.id]?.playedCount ?: 0) > 0 }.sortedByDescending { stats[it.id]?.playedCount }.take(5)
            for (game in favourites) {
                val record = stats.getValue(game.id)
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Look.CreamDeep)
                Text(game.title, fontWeight = FontWeight.Bold)
                Text("${record.winsCount} wins  ·  Best ${grouped(record.bestScore)}  ·  Level ${record.currentLevel}", color = Look.InkSoft)
            }
        }
        for ((name, how, have, need) in listOf(
            Goal("All-rounder", "Win in six different featured games", featuredWins, 6),
            Goal("First win", "Win any game", wins, 1), Goal("Explorer", "Try 5 different games", tried, 5), Goal("Regular", "Win 25 games", wins, 25),
            Goal("Climber", "Reach level 10 in one game", top, 10), Goal("Tourist", "Try 30 different games", tried, 30), Goal("Three in a row", "Play 3 days running", state.config.dailyStreak, 3)
        )) LookCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Canvas(Modifier.size(46.dp)) { drawCookieStar(center, size.width * .42f, 0f, have >= need) }
                Column(Modifier.weight(1f)) {
                    Text(name, fontSize = 18.sp, fontWeight = FontWeight.Black); Text(how, fontSize = 15.sp, color = Look.InkSoft)
                }
                Text(if (have >= need) "Done" else "$have of $need", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (have >= need) Look.Leaf else Look.Accent)
            }
        }
    }
}

private data class Goal(val name: String, val how: String, val have: Int, val need: Int)

@Composable
internal fun OwnItScreen(state: TopGamesUiState, store: TopGamesStore) = QuietPage("Keep every game", Sky.now(), store::openHome) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CoverFan(150.dp) }
    Section("Pay once, yours for good") {
        Text("All ${availableGames().size} games for ${TopGamesStore.LIFETIME_PRICE}. No subscription, no ads, nothing else to buy.", fontSize = 16.sp, lineHeight = 23.sp, color = Look.InkSoft)
        // Buying isn't connected yet, so this page must not pretend to sell.
        LookButton("All games are open now", Modifier.fillMaxWidth().padding(top = 16.dp), quiet = true, onClick = store::openHome)
    }
}
