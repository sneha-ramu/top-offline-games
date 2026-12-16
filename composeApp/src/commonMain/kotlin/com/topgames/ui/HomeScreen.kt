package com.topgames.ui

import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.ui.games.Rebuilts

internal enum class Shelf(val label: String, val icon: ImageVector) {
    ALL("Games", Icons.Rounded.SportsEsports),
    SAVED("Saved", Icons.Rounded.Bookmark),
    FAVOURITES("Favourites", Icons.Rounded.Favorite)
}

/** Lives above the screens, so coming back from a game lands exactly where you left. */
@Stable
internal class HomePlace {
    var shelf by mutableStateOf(Shelf.ALL)
    var search by mutableStateOf("")
    val grid = LazyGridState()
    internal var key = ""
}

/** Plain names for the groups. The app's own tab list keeps its ids, so saved settings and shortcuts still work. */
internal val VaultTab.plain: String
    get() = when (this) {
        VaultTab.HOME -> "Everything"
        VaultTab.DAILY -> "Quick puzzles"
        VaultTab.BOARD -> "Board games"
        VaultTab.LOGIC -> "Logic"
        VaultTab.WORDS -> "Words"
        VaultTab.ARCADE -> "Cards & tables"
        VaultTab.PARTY -> "Sports & party"
        VaultTab.ACTION -> "Arcade"
        VaultTab.BRAIN -> "Brain"
        VaultTab.ZEN -> "Calm"
    }

/** Lets a sideways-scrolling row run to the very edge of the screen. */
private fun Modifier.bleed(by: Dp) = layout { m, limits ->
    val extra = by.roundToPx()
    val p = m.measure(limits.copy(minWidth = 0, maxWidth = limits.maxWidth + extra * 2))
    layout((p.width - extra * 2).coerceAtLeast(0), p.height) { p.place(-extra, 0) }
}

/** Who you play with, in words anyone understands. */
internal fun playersLabel(g: VaultGame): String = when {
    g.isTwoPlayer && g.supportsThinkingBot -> "1 or 2 players"
    g.isTwoPlayer -> "2 players"
    g.supportsThinkingBot -> "You vs computer"
    else -> "1 player"
}

/** Games rebuilt to the new standard. Grows one by one. */
internal val RebuiltGames by lazy { setOf(GameId.GEM_CRUSH.id, GameId.BLOCK_CLEAR.id, "european_roulette") + Rebuilts.keys }

/** A small world for each game: its own sky and ground in its colour, with the game's pieces standing on it. */
@Composable
internal fun GameCover(game: VaultGame, modifier: Modifier = Modifier) {
    val world = modifier.worldPicture(remember(game.id, Look.dark) { Scene.forGame(game.id, "own", Look.dark) })
    if (game.id == GameId.GEM_CRUSH.id) {
        Canvas(world) {
            val u = minOf(size.width * .30f, size.height * .50f); val c = Offset(size.width / 2, size.height * .50f)
            drawSweet(2, 0, c + Offset(-u * 1.02f, -u * .30f), u * .86f)
            drawSweet(3, SugarPopEngine.ROW, c + Offset(u * 1.04f, -u * .22f), u * .88f)
            drawSweet(4, 0, c + Offset(-u * .56f, u * .44f), u * .92f)
            drawSweet(5, 0, c + Offset(u * .58f, u * .46f), u * .92f)
            drawSweet(0, 0, c + Offset(0f, -u * .22f), u * 1.22f)
        }
        return
    }
    val accent = Color(game.accentHex)
    val ink = rememberTextMeasurer()
    Rebuilts[game.id]?.let { r -> Canvas(world) { r.cover(this, ink) }; return }
    val drawn = game.legacyGameId?.let { it in DrawnCovers } == true
    if (hasDrawnCover(game.id)) Canvas(world) { drawNamedCover(game.id, accent, ink) }
    else if (drawn) Canvas(world) { drawGamePieces(game.legacyGameId!!, accent, ink) }
    else VaultGameCardArtwork(game, world)
}

@Composable
internal fun HomeScreen(state: TopGamesUiState, store: TopGamesStore, place: HomePlace) {
    val sky = Sky.now()
    val kids = state.config.kidsSafeModeEnabled
    var askParent by remember { mutableStateOf(false) }
    val all = remember(kids) { (if (kids) GameCatalog500.uniqueKidsSafeGames else GameCatalog500.uniqueGames).sortedByDescending { it.id in RebuiltGames } }
    val saved = remember(state.savedGameIds, state.config.endlessGames, kids) { all.filter { state.isWaiting(it.id) }.sortedBy { state.config.recentGameIds.indexOf(it.id).let { i -> if (i < 0) 99 else i } } }
    val q = place.search.trim()
    val games = when {
        q.isNotEmpty() -> all.filter { g -> g.title.contains(q, true) || g.subtitle.contains(q, true) || g.category.tab.plain.contains(q, true) }
        place.shelf == Shelf.SAVED -> saved
        place.shelf == Shelf.FAVOURITES -> all.filter { it.id in state.config.favoriteGameIds }
        kids || state.activeTab == VaultTab.HOME -> all
        else -> all.filter { it.category.tab == state.activeTab }
    }
    val featured = saved.firstOrNull() ?: all.first()
    val front = q.isEmpty() && place.shelf == Shelf.ALL && state.activeTab == VaultTab.HOME
    LaunchedEffect(place.shelf, state.activeTab, q) { if (place.key != "${place.shelf}${state.activeTab}$q") { place.key = "${place.shelf}${state.activeTab}$q"; place.grid.scrollToItem(0) } }

    val shift by remember { derivedStateOf { ((place.grid.firstVisibleItemIndex * 160 + place.grid.firstVisibleItemScrollOffset) / 9000f).coerceIn(0f, 1f) } }
    BoxWithConstraints(Modifier.fillMaxSize().drawBehind { drawSky(sky, shift, if (size.width < size.height) Offset(.83f, .105f) else Offset(.84f, .13f)) }) {
        val wide = maxWidth >= 840.dp
        Row(Modifier.fillMaxSize()) {
            if (wide) SidePanel(state, store, place, all, saved.size, kids) { askParent = true }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                LazyVerticalGrid(
                    GridCells.Adaptive(if (wide) 190.dp else 156.dp), state = place.grid, modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = if (wide) 28.dp else 16.dp, end = if (wide) 28.dp else 16.dp, bottom = if (wide) 40.dp else 120.dp,
                        top = 14.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                    ),
                    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) { Greeting(sky, state, kids, all.size, wide) { askParent = true } }
                    if (!wide) item(span = { GridItemSpan(maxLineSpan) }) { SearchBox(place.search, all.size) { place.search = it } }
                    if (front) item(span = { GridItemSpan(maxLineSpan) }) { Feature(store, featured, saved.isNotEmpty(), featured.id in state.config.endlessGames, wide) }
                    if (front && !kids) item(span = { GridItemSpan(maxLineSpan) }) { TodayRow(store, sky, state.config.dailyStreak) }
                    if (!wide && !kids && q.isEmpty() && place.shelf == Shelf.ALL) item(span = { GridItemSpan(maxLineSpan) }) { GroupChips(state.activeTab) { store.selectTab(it) } }
                    if (games.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { EmptyShelf(place.shelf, q) }
                    items(if (front) games.filterNot { it.id == featured.id } else games, key = { it.id }) { g ->
                        GameTile(g, store.statsFor(g), g.id in state.config.favoriteGameIds, state.isWaiting(g.id), { store.toggleFavoriteGame(g) }) { store.openVaultGame(g) }
                    }
                }
                if (!wide) BottomBar(place, saved.size, Modifier.align(Alignment.BottomCenter)) { store.selectTab(VaultTab.HOME) }
            }
        }
        // Once the page moves, the clock gets a plain strip behind it and the settings button steps aside.
        val atTop by remember { derivedStateOf { place.grid.firstVisibleItemIndex == 0 && place.grid.firstVisibleItemScrollOffset < 40 } }
        AnimatedVisibility(!atTop, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(sky.top.copy(alpha = .94f)))
        }
        if (!kids) AnimatedVisibility(
            !wide && atTop, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 16.dp, end = 16.dp), enter = fadeIn(), exit = fadeOut()
        ) { LookIcon(Icons.Rounded.Settings, "Settings") { store.openSettings() } }
    }
    if (askParent) GrownUpGate({ askParent = false }) { askParent = false; store.setKidsSafeMode(false) }
}

@Composable
private fun Greeting(sky: Sky, state: TopGamesUiState, kids: Boolean, count: Int, wide: Boolean, onLeaveKids: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(end = if (wide || kids) 0.dp else 60.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (kids) "Kids mode" else Sky.greeting(), fontSize = if (wide) 34.sp else 28.sp, lineHeight = if (wide) 40.sp else 34.sp, fontWeight = FontWeight.Black, color = sky.onSky)
            Text(
                if (kids) "$count gentle games, no ads" else "$count games, no ads, no internet",
                fontSize = 15.sp, lineHeight = 20.sp, color = sky.onSky.copy(alpha = .86f)
            )
        }
        if (kids) LookButton("Leave", icon = Icons.Rounded.Lock, height = 46.dp, onClick = onLeaveKids)
    }
}

@Composable
private fun SearchBox(value: String, count: Int, onChange: (String) -> Unit) {
    Surface(Modifier.fillMaxWidth().height(50.dp), shape = CircleShape, color = Look.Cream, shadowElevation = 3.dp) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, null, tint = Look.Accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text("Find a game", fontSize = 16.sp, color = Look.InkSoft)
                BasicTextField(value, onChange, Modifier.fillMaxWidth().semantics { contentDescription = "Search $count games" }, singleLine = true, textStyle = TextStyle(fontSize = 16.sp, color = Look.Ink), cursorBrush = SolidColor(Look.Plum))
            }
            if (value.isNotEmpty()) LookIcon(Icons.Rounded.Close, "Clear search", plain = true) { onChange("") }
        }
    }
}

/** The one big card. If a game is waiting it offers exactly that, otherwise it suggests one. */
@Composable
private fun Feature(store: TopGamesStore, game: VaultGame, waiting: Boolean, endless: Boolean, wide: Boolean) {
    val level = store.statsFor(game).currentLevel
    Surface(onClick = { store.openVaultGame(game) }, shape = RoundedCornerShape(30.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
        val words: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (waiting) "Waiting for you" else if (game.id in RebuiltGames) "Newly rebuilt" else "Try this one", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Look.Berry)
                Text(game.title, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Black)
                Text(if (waiting) (if (endless) "Endless" else "Level $level") + ", right where you stopped" else game.subtitle, fontSize = 15.sp, lineHeight = 20.sp, color = Look.InkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        val go: @Composable (Modifier) -> Unit = { m -> LookButton(if (waiting) "Carry on" else "Play", m, Icons.Rounded.PlayArrow) { store.openVaultGame(game) } }
        if (wide) Row(Modifier.height(196.dp), verticalAlignment = Alignment.CenterVertically) {
            GameCover(game, Modifier.weight(1.1f).fillMaxHeight())
            Column(Modifier.weight(1f).padding(28.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) { words(Modifier); go(Modifier.widthIn(min = 170.dp)) }
        } else Column {
            GameCover(game, Modifier.fillMaxWidth().height(158.dp))
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { words(Modifier); go(Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun TodayRow(store: TopGamesStore, sky: Sky, days: Int) {
    val games = remember { store.todaysDailyLineup() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Today's puzzles", Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.Black, color = sky.onSky, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (days > 1) Row(Modifier.clip(CircleShape).background(Look.Cream).padding(start = 8.dp, end = 12.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = Look.Berry, modifier = Modifier.size(18.dp))
                Text("$days days in a row", fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = Look.Ink, maxLines = 1, softWrap = false)
            }
        }
        Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            games.forEach { id ->
                val done = store.isDailyCompletedToday(id)
                Surface(onClick = { store.openGame(id, dailyChallenge = true) }, shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 3.dp, modifier = Modifier.width(132.dp)) {
                    Column {
                        Box {
                            GameCover(GameCatalog500.fromLegacy(id), Modifier.fillMaxWidth().height(76.dp))
                            if (done) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(Look.Leaf), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, "Done today", tint = Color.White, modifier = Modifier.size(18.dp)) }
                        }
                        Text(GameCatalog500.fromLegacy(id).title, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupChips(active: VaultTab, onPick: (VaultTab) -> Unit) =
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VaultTab.entries.forEach { LookChip(it.plain, it == active) { onPick(it) } }
    }

@Composable
private fun GameTile(game: VaultGame, stats: GameStats, loved: Boolean, saved: Boolean, onLove: () -> Unit, onOpen: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Surface(onClick = onOpen, interactionSource = touch, modifier = Modifier.pressSink(touch), shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 4.dp) {
        Column {
            Box {
                GameCover(game, Modifier.fillMaxWidth().height(112.dp))
                if (saved) Tag("Saved", Look.Leaf, Modifier.align(Alignment.BottomStart)) else if (game.id in RebuiltGames) Tag("New look", Look.Berry, Modifier.align(Alignment.BottomStart))
            }
            Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(game.title, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Black, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (stats.winsCount > 0) "Level ${stats.currentLevel}" else playersLabel(game), fontSize = 13.sp, lineHeight = 17.sp, color = Look.InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                LookIcon(if (loved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (loved) "Remove ${game.title} from favourites" else "Add ${game.title} to favourites", on = loved, plain = true, onClick = onLove)
            }
        }
    }
}

@Composable
private fun Tag(text: String, color: Color, modifier: Modifier) =
    Text(text, modifier.padding(8.dp).clip(CircleShape).background(color).padding(horizontal = 10.dp, vertical = 4.dp), color = Color.White, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold)

@Composable
private fun EmptyShelf(shelf: Shelf, search: String) = LookCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
    Column(Modifier.padding(26.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (search.isNotEmpty()) "No game called \"$search\"" else if (shelf == Shelf.SAVED) "No games waiting" else "No favourites yet", fontSize = 20.sp, fontWeight = FontWeight.Black)
        Text(
            if (search.isNotEmpty()) "Try a shorter word, like \"card\" or \"ball\"." else if (shelf == Shelf.SAVED) "Leave a game part-way and it waits here for you." else "Tap the heart on any game to keep it here.",
            fontSize = 16.sp, lineHeight = 22.sp, color = Look.InkSoft
        )
    }
}

@Composable
private fun BottomBar(place: HomePlace, waiting: Int, modifier: Modifier, onHome: () -> Unit) {
    Surface(modifier.navigationBarsPadding().padding(horizontal = 22.dp, vertical = 12.dp).widthIn(max = 460.dp), shape = RoundedCornerShape(32.dp), color = Look.Cream, shadowElevation = 12.dp) {
        Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Shelf.entries.forEach { s ->
                val on = place.shelf == s
                Surface(
                    onClick = { if (s == Shelf.ALL && on) onHome(); place.search = ""; place.shelf = s }, modifier = Modifier.weight(1f).height(54.dp),
                    shape = RoundedCornerShape(26.dp), color = if (on) Look.Plum else Color.Transparent, contentColor = if (on) Color.White else Look.InkSoft
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(s.icon, null, Modifier.size(22.dp))
                        Text(if (s == Shelf.SAVED && waiting > 0) "${s.label} ($waiting)" else s.label, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun SidePanel(state: TopGamesUiState, store: TopGamesStore, place: HomePlace, all: List<VaultGame>, waiting: Int, kids: Boolean, onLeaveKids: () -> Unit) {
    Surface(Modifier.width(262.dp).fillMaxHeight().padding(16.dp), shape = RoundedCornerShape(30.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
        Column(Modifier.padding(16.dp)) {
            Text("Top Offline Games", Modifier.padding(start = 10.dp, top = 6.dp, bottom = 14.dp), fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            Surface(shape = CircleShape, color = Look.CreamDeep) { SearchBoxPlain(place.search) { place.search = it } }
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                val browsing = place.shelf == Shelf.ALL && place.search.isEmpty()
                if (kids) PanelLine("Kids games", all.size, browsing) { place.shelf = Shelf.ALL; place.search = "" }
                else VaultTab.entries.forEach { tab ->
                    PanelLine(tab.plain, if (tab == VaultTab.HOME) all.size else all.count { it.category.tab == tab }, browsing && state.activeTab == tab) { place.shelf = Shelf.ALL; place.search = ""; store.selectTab(tab) }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp, horizontal = 10.dp), color = Look.CreamDeep)
                PanelLine("Saved games", waiting, place.shelf == Shelf.SAVED) { place.search = ""; place.shelf = Shelf.SAVED }
                PanelLine("Favourites", all.count { it.id in state.config.favoriteGameIds }, place.shelf == Shelf.FAVOURITES) { place.search = ""; place.shelf = Shelf.FAVOURITES }
            }
            if (kids) LookButton("Leave kids mode", Modifier.fillMaxWidth(), Icons.Rounded.Lock, quiet = true, height = 48.dp, onClick = onLeaveKids)
            else LookButton("Settings", Modifier.fillMaxWidth(), Icons.Rounded.Settings, quiet = true, height = 48.dp) { store.openSettings() }
        }
    }
}

@Composable
private fun SearchBoxPlain(value: String, onChange: (String) -> Unit) = Row(Modifier.height(44.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(Icons.Rounded.Search, null, tint = Look.Accent, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
    Box(Modifier.weight(1f)) {
        if (value.isEmpty()) Text("Find a game", fontSize = 15.sp, color = Look.InkSoft)
        BasicTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(fontSize = 15.sp, color = Look.Ink), cursorBrush = SolidColor(Look.Plum))
    }
    if (value.isNotEmpty()) LookIcon(Icons.Rounded.Close, "Clear search", size = 40.dp, plain = true) { onChange("") }
}

@Composable
private fun PanelLine(label: String, count: Int, on: Boolean, onClick: () -> Unit) =
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = if (on) Look.Plum else Color.Transparent, contentColor = if (on) Color.White else Look.Ink, modifier = Modifier.fillMaxWidth().height(42.dp)) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$count", fontSize = 14.sp, color = if (on) Color.White.copy(alpha = .8f) else Look.InkSoft)
        }
    }

/** Keeps small hands out of settings. */
@Composable
internal fun GrownUpGate(onDismiss: () -> Unit, onPass: () -> Unit) {
    val (a, b) = remember { listOf(7 to 8, 6 to 9, 8 to 7, 9 to 6, 7 to 9, 8 to 8).random() }
    var typed by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Look.Cream, titleContentColor = Look.Ink, textContentColor = Look.Ink,
        title = { Text("For grown-ups", fontSize = 22.sp, fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("What is $a × $b?", fontSize = 18.sp)
                OutlinedTextField(typed, { typed = it.filter(Char::isDigit).take(3); wrong = false }, singleLine = true, isError = wrong, supportingText = if (wrong) ({ Text("Not quite. Have another go.") }) else null)
            }
        },
        confirmButton = { LookButton("Leave kids mode", height = 46.dp) { if (typed.toIntOrNull() == a * b) onPass() else wrong = true } },
        dismissButton = { TextButton(onDismiss) { Text("Stay here", fontSize = 15.sp, fontWeight = FontWeight.Bold) } }
    )
}
