@file:OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)

package com.topgames.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.ui.games.Rebuilts
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import kotlin.math.roundToInt

/** Lives above the screens, so coming back from a game lands exactly where you left: the tab, the search, every row's scroll and the page in My games. */
@Stable
internal class HomePlace {
    var tab by mutableStateOf(HomeTab.HOME)
    var search by mutableStateOf("")
    /** The kind picked in All games; null shows every game. */
    var section by mutableStateOf<Section?>(null)
    /** 0 = Saved, 1 = Favourites. */
    var minePage by mutableStateOf(0)
    val home = LazyGridState()
    val all = LazyGridState()
    val chips = LazyListState()
    val mine = listOf(LazyGridState(), LazyGridState())
    private val rows = HashMap<Section, LazyListState>()
    fun row(s: Section): LazyListState = rows.getOrPut(s) { LazyListState() }
    /** The grown-up sum on screen: "leave" for leaving kids mode, "parent" for parent controls, null for none. */
    var gate by mutableStateOf<String?>(null)
    internal var homeKey = ""
    internal var allKey = ""

    /** Opens All games on one kind (or on everything). */
    fun browse(s: Section?) { section = s; tab = HomeTab.ALL }
    fun openMine(page: Int) { minePage = page; tab = HomeTab.MINE }
    val grid: LazyGridState get() = when (tab) { HomeTab.HOME -> home; HomeTab.ALL -> all; HomeTab.MINE -> mine[minePage] }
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
    val ink = rememberTextMeasurer()
    if (canKeepCover(game)) Canvas(world) { drawCoverArtSafely(game, ink) } else VaultGameCardArtwork(game, world)
}

/** Every list the home hub shows, worked out from the saved state alone. In kids mode only games a child may play appear anywhere. */
internal class HomeLists(
    val all: List<VaultGame>, val kinds: Map<Section, List<VaultGame>>, val saved: List<VaultGame>,
    val loved: List<VaultGame>, val recent: List<VaultGame>, val featured: VaultGame?
)

internal fun homeLists(state: TopGamesUiState, casino: Boolean = SHOW_CASINO_GAMES): HomeLists {
    val cfg = state.config
    val kids = cfg.kidsSafeModeEnabled
    val all = rankGames(if (kids) kidsGames(cfg.kidsOffGameIds) else GameCatalog500.uniqueGames.filter { casino || !isBettingGame(it) }, cfg.statsByGame)
    val kinds = Section.kinds(kids, casino).associateWith { s -> all.filter { s.has(it) } }.filterValues { it.isNotEmpty() }
    val saved = all.filter { state.isWaiting(it.id) }.sortedBy { cfg.recentGameIds.indexOf(it.id).let { i -> if (i < 0) 99 else i } }
    val loved = all.filter { it.id in cfg.favoriteGameIds }
    val featured = saved.firstOrNull() ?: all.firstOrNull()
    val byId = all.associateBy { it.id }
    val recent = (saved + cfg.recentGameIds.mapNotNull { byId[it] }).distinctBy { it.id }.filterNot { it.id == featured?.id }
    return HomeLists(all, kinds, saved, loved, recent, featured)
}

/** How many tiles a row on Home shows before its "See all" card. */
private const val InRow = 14

/** Everything the three places share, worked out once per change. */
private class Hub(
    val state: TopGamesUiState, val store: TopGamesStore, val place: HomePlace, val sky: Sky, val kids: Boolean,
    val all: List<VaultGame>, val kinds: Map<Section, List<VaultGame>>, val saved: List<VaultGame>, val loved: List<VaultGame>,
    val recent: List<VaultGame>, val featured: VaultGame?, val words: Map<String, String>,
    val wide: Boolean, val roomy: Boolean, val side: Dp, val cell: Dp, val tileW: Dp, val top: Dp, val bottom: Dp
) {
    val cells get() = GridCells.Adaptive(cell)
    fun find(list: List<VaultGame>, q: String) = if (q.isEmpty()) list else list.filter { matches(words[it.id] ?: it.title.lowercase(), q) }

    @Composable
    fun Tile(g: VaultGame, modifier: Modifier = Modifier) = GameTile(
        g, store.statsFor(g), g.id in state.config.favoriteGameIds, state.isWaiting(g.id), modifier, { store.toggleFavoriteGame(g) }
    ) { CoverPainter.stop(); store.openVaultGame(g) }
}

@Composable
internal fun HomeScreen(state: TopGamesUiState, store: TopGamesStore, place: HomePlace) {
    val sky = Sky.now()
    val cfg = state.config
    val kids = cfg.kidsSafeModeEnabled
    val lists = remember(kids, cfg.kidsOffGameIds, cfg.statsByGame, cfg.favoriteGameIds, cfg.recentGameIds, cfg.endlessGames, state.savedGameIds) { homeLists(state) }
    val words = remember(kids, cfg.kidsOffGameIds) { lists.all.associate { it.id to searchText(it) } }
    val all = lists.all; val kinds = lists.kinds; val saved = lists.saved; val loved = lists.loved; val featured = lists.featured; val recent = lists.recent
    LaunchedEffect(kinds) { if (place.section != null && place.section !in kinds) place.section = null }
    // Leaving Home (to a game, settings or parent controls): the cover painter stops first, waiting for the cover in hand,
    // because game screens draw with some of the same kits and those kits are not made for two threads.
    if (state.currentScreen != VaultScreen.HOME) CoverPainter.stop()
    val density = LocalDensity.current
    val fonts = LocalFontFamilyResolver.current

    BoxWithConstraints(Modifier.fillMaxSize().drawBehind {
        val g = place.grid
        val shift = ((g.firstVisibleItemIndex * 160 + g.firstVisibleItemScrollOffset) / 9000f).coerceIn(0f, 1f)
        drawSky(sky, shift, if (size.width < size.height) Offset(.83f, .105f) else Offset(.84f, .13f))
    }) {
        val wide = maxWidth >= 840.dp
        val roomy = maxWidth >= 600.dp
        val narrow = maxWidth < 380.dp
        val top = 14.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        // Made again only when something it shows changes, never because the page scrolled, so the rows and tiles on
        // screen are not built again while a finger is moving them.
        val hub = remember(state, store, place, sky, kids, lists, words, wide, roomy, narrow, top) {
            Hub(
                state, store, place, sky, kids, all, kinds, saved, loved, recent, featured, words, wide, roomy,
                side = if (wide) 28.dp else if (roomy) 24.dp else 16.dp, cell = if (wide) 186.dp else if (narrow) 138.dp else 156.dp,
                tileW = if (wide) 184.dp else if (roomy) 172.dp else if (narrow) 146.dp else 158.dp,
                top = top, bottom = if (wide) 40.dp else 120.dp
            )
        }
        // Right after the first frame the painter starts making the covers of every row, nearest first and off the main
        // thread, so a swipe only shows pictures that are already made: today's puzzles and the first three of every row,
        // then the next three of every row, as many as the cache holds with room to spare. Rows ask for more as they are swiped sideways (see ShelfRow).
        val coverW = with(density) { hub.tileW.roundToPx() }; val coverH = with(density) { 112.dp.roundToPx() }
        val dayW = with(density) { 132.dp.roundToPx() }; val dayH = with(density) { 76.dp.roundToPx() }
        val dark = Look.dark
        val onHome = state.currentScreen == VaultScreen.HOME
        LaunchedEffect(density, fonts, onHome) { if (onHome) { withFrameNanos { }; CoverPainter.run(density, fonts) } }
        LaunchedEffect(lists, dark, coverW) {
            withFrameNanos { }
            val rows = listOf(recent, kinds[Section.TOP].orEmpty(), loved) + kinds.filterKeys { it != Section.TOP }.values
            val shelves = rows.filter { it.isNotEmpty() }.map { it.take(InRow).filter(::canKeepCover) }
            val today = if (kids) emptyList() else store.todaysDailyLineup().map { GameCatalog500.fromLegacy(it) }.filter(::canKeepCover)
            CoverPainter.want(
                today.map { CoverOrder(it, dayW, dayH, dark, soon = false) } +
                    listOf(0 until 3, 3 until 6).flatMap { band -> shelves.flatMap { row -> band.mapNotNull { row.getOrNull(it) } } }
                        .distinctBy { it.id }.take(CoverCache.fits(coverW, coverH))
                        .map { CoverOrder(it, coverW, coverH, dark, soon = false) }
            )
        }
        Row(Modifier.fillMaxSize()) {
            if (wide) SidePanel(hub)
            Box(Modifier.weight(1f).fillMaxHeight()) {
                AnimatedContent(
                    targetState = place.tab, modifier = Modifier.fillMaxSize(), label = "tab",
                    transitionSpec = {
                        val way = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        (fadeIn(tween(240)) + slideInHorizontally(tween(280)) { it / 10 * way }) togetherWith
                            (fadeOut(tween(160)) + slideOutHorizontally(tween(280)) { -it / 14 * way })
                    }
                ) { tab ->
                    when (tab) {
                        HomeTab.HOME -> HomePage(hub)
                        HomeTab.ALL -> AllPage(hub)
                        HomeTab.MINE -> MinePage(hub)
                    }
                }
                if (!wide) BottomBar(hub, Modifier.align(Alignment.BottomCenter))
            }
        }
        TopShade(place, sky, Modifier.align(Alignment.TopCenter))
        if (!kids) SettingsCorner(place, wide, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 16.dp, end = hub.side)) { CoverPainter.stop(); store.openSettings() }
    }
    when (place.gate) {
        "leave" -> GrownUpGate({ place.gate = null }) { place.gate = null; store.setKidsSafeMode(false) }
        "parent" -> GrownUpGate({ place.gate = null }, "Open") { place.gate = null; CoverPainter.stop(); store.openParentControls() }
    }
}

/**
 * Once the page moves, the clock gets a plain strip behind it. Reads the scroll itself, so when the strip comes and goes
 * only this small piece is built again, not the whole page (that once made the first swipe after opening stick).
 */
@Composable
private fun TopShade(place: HomePlace, sky: Sky, modifier: Modifier) {
    val atTop by remember(place) { derivedStateOf { place.grid.firstVisibleItemIndex == 0 && place.grid.firstVisibleItemScrollOffset < 40 } }
    AnimatedVisibility(!atTop, modifier, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(sky.top.copy(alpha = .94f)))
    }
}

/** The settings button, which steps aside once the page moves. Like [TopShade], it reads the scroll on its own. */
@Composable
private fun SettingsCorner(place: HomePlace, wide: Boolean, modifier: Modifier, onOpen: () -> Unit) {
    val show by remember(place, wide) { derivedStateOf { !wide && (place.tab == HomeTab.MINE || (place.grid.firstVisibleItemIndex == 0 && place.grid.firstVisibleItemScrollOffset < 40)) } }
    AnimatedVisibility(show, modifier, enter = fadeIn(), exit = fadeOut()) { LookIcon(Icons.Rounded.Settings, "Settings", onClick = onOpen) }
}

private fun LazyGridScope.full(key: String, type: String = key, content: @Composable LazyGridItemScope.() -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = type, content = content)

/** Home: the game to carry on, today's puzzles, then one sideways row for each kind of game. */
@Composable
private fun HomePage(hub: Hub) {
    val place = hub.place
    val q = place.search.trim()
    val found = remember(hub.all, q) { hub.find(hub.all, q) }
    // Typing jumps straight to the results; clearing brings the rows back.
    LaunchedEffect(q.isEmpty()) { val k = if (q.isEmpty()) "" else "q"; if (place.homeKey != k) { place.homeKey = k; place.home.scrollToItem(0) } }
    LazyVerticalGrid(
        hub.cells, state = place.home, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = hub.side, end = hub.side, top = hub.top, bottom = hub.bottom),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        full("hello") { Greeting(hub.sky, hub.kids, hub.all.size, hub.wide, { place.gate = "parent" }) { place.gate = "leave" } }
        if (!hub.wide) full("search") { SearchBox(place.search, hub.all.size) { place.search = it } }
        if (q.isNotEmpty()) {
            full("found") { ResultLine(hub.sky, if (found.isEmpty()) "" else "${found.size} ${if (found.size == 1) "game" else "games"} found") }
            if (found.isEmpty()) full("none") { NoMatch(q, null) { place.search = "" } }
            items(found, key = { it.id }, contentType = { "game" }) { g -> hub.Tile(g) }
        } else {
            val f = hub.featured
            if (f == null) full("nothing") {
                Empty(Icons.Rounded.Shield, 0xFF1E9FD8, "No games turned on", "A grown-up can choose games for kids mode in parent controls.", "Parent controls", Icons.Rounded.Shield) { place.gate = "parent" }
            } else full("feature") { Feature(hub.store, f, hub.saved.isNotEmpty(), f.id in hub.state.config.endlessGames, hub.roomy) }
            if (!hub.kids) full("today") { TodayRow(hub.store, hub.sky, hub.state.config.dailyStreak, hub.side) }
            if (hub.recent.isNotEmpty()) full("row_recent", "row") { ShelfRow(hub, Section.RECENT, hub.recent) { place.openMine(0) } }
            hub.kinds[Section.TOP]?.let { top -> full("row_top", "row") { ShelfRow(hub, Section.TOP, top) { place.browse(Section.TOP) } } }
            if (hub.loved.isNotEmpty()) full("row_loved", "row") { ShelfRow(hub, Section.FAVOURITES, hub.loved) { place.openMine(1) } }
            for ((s, list) in hub.kinds) if (s != Section.TOP) full("row_${s.name}", "row") { ShelfRow(hub, s, list) { place.browse(s) } }
            if (hub.all.isNotEmpty()) full("everything") { EveryGameCard(hub.all.size) { place.browse(null) } }
        }
    }
}

/** All games: every game in one grid, with the kinds as chips to narrow it down. */
@Composable
private fun AllPage(hub: Hub) {
    val place = hub.place
    val q = place.search.trim()
    val pick = place.section
    val list = remember(hub.all, hub.kinds, pick, q) { hub.find(pick?.let { hub.kinds[it] } ?: hub.all, q) }
    LaunchedEffect(pick, q) { val k = "$pick|$q"; if (place.allKey != k) { place.allKey = k; place.all.scrollToItem(0) } }
    LazyVerticalGrid(
        hub.cells, state = place.all, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = hub.side, end = hub.side, top = hub.top, bottom = hub.bottom),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        full("title") {
            PageTitle(
                hub.sky, pick?.title ?: "All games",
                when {
                    q.isNotEmpty() -> "${list.size} ${if (list.size == 1) "game" else "games"} found" + (pick?.let { " in ${it.title}" } ?: "")
                    pick != null -> "${list.size} games"
                    else -> "${hub.all.size} games, every one offline"
                },
                hub.wide || hub.kids
            )
        }
        if (!hub.wide) full("search") { SearchBox(place.search, hub.all.size) { place.search = it } }
        full("chips") { KindChips(hub) }
        if (list.isEmpty()) full("none") {
            NoMatch(q, pick) { if (pick != null && hub.find(hub.all, q).isNotEmpty()) place.section = null else place.search = "" }
        }
        items(list, key = { it.id }, contentType = { "game" }) { g -> hub.Tile(g) }
    }
}

/** My games: what is waiting and what you love, side by side, with a switch on top and a swipe between them. */
@Composable
private fun MinePage(hub: Hub) {
    val place = hub.place
    val pager = rememberPagerState(place.minePage) { 2 }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { place.minePage = it } }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = hub.side, end = hub.side, top = hub.top), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PageTitle(hub.sky, "My games", "Saved and loved, in one place", hub.wide || hub.kids)
            MineSwitch(pager, hub.saved.size, hub.loved.size) { scope.launch { pager.animateScrollToPage(it) } }
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { it }) { page ->
            val list = if (page == 0) hub.saved else hub.loved
            LazyVerticalGrid(
                hub.cells, state = place.mine[page], modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = hub.side, end = hub.side, top = 16.dp, bottom = hub.bottom),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (list.isEmpty()) full("empty") {
                    if (page == 0) Empty(Icons.Rounded.BookmarkBorder, Section.RECENT.tint, "Nothing saved yet", "Leave any game part-way and it waits here, right where you stopped.", "Find a game") { place.browse(null) }
                    else Empty(Icons.Rounded.FavoriteBorder, Section.FAVOURITES.tint, "No favourites yet", "Tap the heart on any game to keep it here, one tap away.", "Browse games") { place.browse(null) }
                }
                items(list, key = { it.id }, contentType = { "game" }) { g -> hub.Tile(g) }
            }
        }
    }
}

@Composable
private fun Greeting(sky: Sky, kids: Boolean, count: Int, wide: Boolean, onParent: () -> Unit, onLeaveKids: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(end = if (wide || kids) 0.dp else 60.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (kids) "Kids mode" else Sky.greeting(), fontSize = if (wide) 34.sp else 28.sp, lineHeight = if (wide) 40.sp else 34.sp, fontWeight = FontWeight.Black, color = sky.onSky)
            Text(
                if (kids) "$count gentle games" else "$count games, no ads, no internet",
                fontSize = 15.sp, lineHeight = 20.sp, color = sky.onSky.copy(alpha = .86f)
            )
        }
        if (kids) {
            LookIcon(Icons.Rounded.Shield, "Parent controls", size = 46.dp, onClick = onParent)
            Spacer(Modifier.width(10.dp))
            LookButton("Leave", icon = Icons.Rounded.Lock, height = 46.dp, onClick = onLeaveKids)
        }
    }
}

@Composable
private fun PageTitle(sky: Sky, title: String, line: String, roomy: Boolean) =
    Column(Modifier.fillMaxWidth().padding(end = if (roomy) 0.dp else 60.dp)) {
        Text(title, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Black, color = sky.onSky, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(line, fontSize = 15.sp, lineHeight = 20.sp, color = sky.onSky.copy(alpha = .86f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

@Composable
private fun ResultLine(sky: Sky, words: String) {
    if (words.isNotEmpty()) Text(words, Modifier.padding(start = 4.dp, top = 2.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = sky.onSky)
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
    Surface(onClick = { CoverPainter.stop(); store.openVaultGame(game) }, shape = RoundedCornerShape(30.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
        val words: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (waiting) "Waiting for you" else if (game.id in TopGameIds) "Most loved" else "Try this one", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Look.Berry)
                Text(game.title, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Black)
                Text(if (waiting) (if (endless) "Endless" else "Level $level") + ", right where you stopped" else game.subtitle, fontSize = 15.sp, lineHeight = 20.sp, color = Look.InkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        val go: @Composable (Modifier) -> Unit = { m -> LookButton(if (waiting) "Carry on" else "Play", m, Icons.Rounded.PlayArrow) { CoverPainter.stop(); store.openVaultGame(game) } }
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
private fun TodayRow(store: TopGamesStore, sky: Sky, days: Int, side: Dp) {
    val games = remember { store.todaysDailyLineup() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Badge(Icons.Rounded.CalendarToday, 0xFF0C8FD0)
            Spacer(Modifier.width(10.dp))
            Text("Today's puzzles", Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.Black, color = sky.onSky, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (days > 1) Row(Modifier.clip(CircleShape).background(Look.Cream).padding(start = 8.dp, end = 12.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = Look.Berry, modifier = Modifier.size(18.dp))
                Text("$days days in a row", fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = Look.Ink, maxLines = 1, softWrap = false)
            }
        }
        Row(Modifier.bleed(side).horizontalScroll(rememberScrollState()).padding(horizontal = side, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            games.forEach { id ->
                val done = store.isDailyCompletedToday(id)
                Surface(onClick = { CoverPainter.stop(); store.openGame(id, dailyChallenge = true) }, shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 3.dp, modifier = Modifier.width(132.dp)) {
                    Column {
                        Box {
                            KeptCover(GameCatalog500.fromLegacy(id), Modifier.fillMaxWidth().height(76.dp))
                            if (done) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(Look.Leaf), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, "Done today", tint = Color.White, modifier = Modifier.size(18.dp)) }
                        }
                        Text(GameCatalog500.fromLegacy(id).title, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** The round coloured mark in front of each row's name. */
@Composable
internal fun Badge(icon: ImageVector, tint: Long, size: Dp = 34.dp) {
    val c = Color(tint)
    Box(
        Modifier.size(size).shadow(3.dp, CircleShape).clip(CircleShape).background(Brush.verticalGradient(listOf(lerp(c, Color.White, .28f), c))),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * .58f)) }
}

/** One kind of game on Home: its name, how many, "See all", and a row of games that swipes sideways and settles on a whole card. */
@Composable
private fun ShelfRow(hub: Hub, section: Section, games: List<VaultGame>, onSeeAll: () -> Unit) {
    val rowState = hub.place.row(section)
    val shown = remember(games) { games.take(InRow) }
    // As the row is swiped sideways, the next covers along are asked for ahead of the finger.
    val density = LocalDensity.current
    val w = with(density) { hub.tileW.roundToPx() }; val h = with(density) { 112.dp.roundToPx() }; val dark = Look.dark
    LaunchedEffect(rowState, shown, w, h, dark) {
        snapshotFlow { rowState.firstVisibleItemIndex }.collect { i ->
            CoverPainter.want(shown.drop(i).take(5).filter(::canKeepCover).map { CoverOrder(it, w, h, dark, soon = true) })
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Badge(section.icon, section.tint)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(section.title, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Black, color = hub.sky.onSky, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${games.size} ${if (games.size == 1) "game" else "games"}", fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = hub.sky.onSky.copy(alpha = .72f), maxLines = 1)
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                onClick = onSeeAll, shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 2.dp,
                modifier = Modifier.height(36.dp).semantics { contentDescription = "See all ${section.title}" }
            ) {
                Row(Modifier.padding(start = 13.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("See all", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    Icon(Icons.Rounded.ChevronRight, null, tint = Look.Accent, modifier = Modifier.size(20.dp))
                }
            }
        }
        LazyRow(
            Modifier.bleed(hub.side), state = rowState, contentPadding = PaddingValues(horizontal = hub.side, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), flingBehavior = rememberSnapFlingBehavior(rowState, SnapPosition.Start)
        ) {
            items(shown, key = { it.id }, contentType = { "game" }) { g -> hub.Tile(g, Modifier.width(hub.tileW)) }
            if (games.size > shown.size) item(key = "more", contentType = "more") { MoreTile(section, games.size, hub.tileW, onSeeAll) }
        }
    }
}

/** The card at the end of a long row: the same size as a game, and it opens the whole kind. */
@Composable
private fun MoreTile(section: Section, count: Int, width: Dp, onOpen: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val c = Color(section.tint)
    Surface(onClick = onOpen, interactionSource = touch, modifier = Modifier.width(width).pressSink(touch), shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 4.dp) {
        Column {
            Box(Modifier.fillMaxWidth().height(112.dp).background(Brush.linearGradient(listOf(lerp(c, Color.White, .22f), lerp(c, Color.Black, .12f)))), contentAlignment = Alignment.Center) {
                Icon(section.icon, null, tint = Color.White.copy(alpha = .16f), modifier = Modifier.size(120.dp).offset(x = 34.dp, y = 18.dp))
                Box(Modifier.size(54.dp).clip(CircleShape).background(Color.White.copy(alpha = .26f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.ArrowForward, null, tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
            Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("See all", fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Black, maxLines = 2, minLines = 2)
                    Text("$count games", fontSize = 13.sp, lineHeight = 17.sp, color = Look.InkSoft, maxLines = 1)
                }
                Spacer(Modifier.size(44.dp))
            }
        }
    }
}

/** The last thing on Home: one tap to the whole collection. */
@Composable
private fun EveryGameCard(count: Int, onOpen: () -> Unit) = LookCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Badge(Icons.Rounded.GridView, 0xFF7A3E8E, 44.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Every game in one place", fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black)
            Text("All $count, sorted by kind", fontSize = 14.sp, lineHeight = 19.sp, color = Look.InkSoft)
        }
        Spacer(Modifier.width(10.dp))
        LookButton("Open", height = 46.dp, onClick = onOpen)
    }
}

/** Kinds to narrow All games down, swiping sideways. */
@Composable
private fun KindChips(hub: Hub) {
    val place = hub.place
    val kinds = hub.kinds.keys.toList()
    LaunchedEffect(place.section) {
        val at = place.section?.let { kinds.indexOf(it) + 1 } ?: 0
        val seen = place.chips.layoutInfo.visibleItemsInfo
        val whole = seen.any { it.index == at && it.offset >= 0 && it.offset + it.size <= place.chips.layoutInfo.viewportEndOffset }
        if (!whole) place.chips.animateScrollToItem((at - 1).coerceAtLeast(0))
    }
    LazyRow(
        Modifier.bleed(hub.side), state = place.chips, contentPadding = PaddingValues(horizontal = hub.side, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "all") { KindChip("All", Icons.Rounded.GridView, 0xFF7A3E8E, hub.all.size, place.section == null) { place.section = null } }
        items(kinds, key = { it.name }) { s -> KindChip(s.title, s.icon, s.tint, hub.kinds[s]?.size ?: 0, place.section == s) { place.section = s } }
    }
}

@Composable
private fun KindChip(label: String, icon: ImageVector, tint: Long, count: Int, on: Boolean, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick, interactionSource = touch, modifier = Modifier.height(42.dp).pressSink(touch).semantics { contentDescription = "$label, $count games" },
        shape = CircleShape, color = if (on) Look.Plum else Look.Cream, contentColor = if (on) Color.White else Look.Ink, shadowElevation = 2.dp
    ) {
        Row(Modifier.padding(start = 12.dp, end = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (on) Color.White else if (Look.dark) lerp(Color(tint), Color.White, .38f) else Color(tint), modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(7.dp))
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            Text("  $count", fontSize = 13.sp, color = if (on) Color.White.copy(alpha = .8f) else Look.InkSoft, maxLines = 1, softWrap = false)
        }
    }
}

/** Saved | Favourites. The plum half follows the finger while the pages are swiped. */
@Composable
private fun MineSwitch(pager: PagerState, saved: Int, loved: Int, onPick: (Int) -> Unit) {
    Surface(Modifier.widthIn(max = 560.dp).fillMaxWidth().height(54.dp), shape = CircleShape, color = Look.Cream, shadowElevation = 3.dp) {
        BoxWithConstraints(Modifier.padding(5.dp)) {
            val half = maxWidth / 2
            Box(
                Modifier.width(half).fillMaxHeight()
                    .offset { IntOffset(((pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, 1f) * half.toPx()).roundToInt(), 0) }
                    .shadow(2.dp, CircleShape).clip(CircleShape).background(Look.Plum)
            )
            Row(Modifier.fillMaxSize()) {
                listOf(Triple("Saved", saved, Icons.Rounded.Bookmark), Triple("Favourites", loved, Icons.Rounded.Favorite)).forEachIndexed { i, (word, n, icon) ->
                    val near = 1f - kotlin.math.abs(pager.currentPage + pager.currentPageOffsetFraction - i).coerceIn(0f, 1f)
                    val ink = lerp(Look.InkSoft, Color.White, near)
                    Row(
                        Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(pager.currentPage == i, role = Role.Tab) { onPick(i) },
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(icon, null, tint = ink, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("$word ($n)", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
internal fun GameTile(game: VaultGame, stats: GameStats, loved: Boolean, saved: Boolean, modifier: Modifier, onLove: () -> Unit, onOpen: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Surface(onClick = onOpen, interactionSource = touch, modifier = modifier.pressSink(touch), shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 4.dp) {
        Column {
            Box {
                KeptCover(game, Modifier.fillMaxWidth().height(112.dp).clipToBounds())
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

/** A friendly card when a page has nothing to show, with one thing to do next. */
@Composable
private fun Empty(icon: ImageVector, tint: Long, title: String, line: String, action: String, actionIcon: ImageVector = Icons.Rounded.Search, onAction: () -> Unit) =
    LookCard(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 30.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Badge(icon, tint, 64.dp)
            Spacer(Modifier.height(4.dp))
            Text(title, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black)
            Text(line, fontSize = 16.sp, lineHeight = 22.sp, color = Look.InkSoft, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            LookButton(action, icon = actionIcon, height = 48.dp, onClick = onAction)
        }
    }

@Composable
private fun NoMatch(q: String, pick: Section?, onFix: () -> Unit) =
    if (pick != null && q.isNotEmpty()) Empty(Icons.Rounded.SearchOff, pick.tint, "No \"$q\" in ${pick.title}", "It may be in another kind of game.", "Search all games", onAction = onFix)
    else Empty(Icons.Rounded.SearchOff, 0xFF7A3E8E, "No game called \"$q\"", "Try a shorter word, like \"card\" or \"ball\".", "Clear search", onAction = onFix)

@Composable
private fun BottomBar(hub: Hub, modifier: Modifier) {
    val place = hub.place
    val scope = rememberCoroutineScope()
    Surface(modifier.navigationBarsPadding().padding(horizontal = 22.dp, vertical = 12.dp).widthIn(max = 460.dp), shape = RoundedCornerShape(32.dp), color = Look.Cream, shadowElevation = 12.dp) {
        Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            HomeTab.entries.forEach { t ->
                val on = place.tab == t
                Surface(
                    onClick = {
                        // Tapping the open tab again goes back to its top.
                        if (on) scope.launch { place.grid.animateScrollToItem(0); if (t == HomeTab.HOME) place.search = "" }
                        place.tab = t
                    },
                    modifier = Modifier.weight(1f).height(56.dp).semantics { contentDescription = t.label },
                    shape = RoundedCornerShape(26.dp), color = if (on) Look.Plum else Color.Transparent, contentColor = if (on) Color.White else Look.InkSoft
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Box {
                            Icon(t.icon, null, Modifier.size(22.dp))
                            if (t == HomeTab.MINE && hub.saved.isNotEmpty()) Text(
                                "${hub.saved.size}", Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-5).dp).clip(CircleShape).background(Look.Berry).padding(horizontal = 5.dp),
                                color = Color.White, fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold
                            )
                        }
                        Text(t.label, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun SidePanel(hub: Hub) {
    val place = hub.place
    Surface(Modifier.width(272.dp).fillMaxHeight().padding(16.dp), shape = RoundedCornerShape(30.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
        Column(Modifier.padding(14.dp)) {
            Text("Top Offline Games", Modifier.padding(start = 10.dp, top = 6.dp, bottom = 14.dp), fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            Surface(shape = CircleShape, color = Look.CreamDeep) { SearchBoxPlain(place.search) { place.search = it; if (place.tab == HomeTab.MINE) place.tab = HomeTab.ALL } }
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PanelLine(Icons.Rounded.Home, null, "Home", null, place.tab == HomeTab.HOME) { place.tab = HomeTab.HOME }
                PanelLine(Icons.Rounded.GridView, null, "All games", hub.all.size, place.tab == HomeTab.ALL && place.section == null) { place.browse(null) }
                PanelLine(Icons.Rounded.Bookmark, null, "My games", hub.saved.size + hub.loved.size, place.tab == HomeTab.MINE) { place.tab = HomeTab.MINE }
                HorizontalDivider(Modifier.padding(vertical = 8.dp, horizontal = 10.dp), color = Look.CreamDeep)
                Text("Kinds of game", Modifier.padding(start = 12.dp, bottom = 4.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft)
                hub.kinds.forEach { (s, list) -> PanelLine(s.icon, s.tint, s.title, list.size, place.tab == HomeTab.ALL && place.section == s) { place.browse(s) } }
            }
            Spacer(Modifier.height(8.dp))
            if (hub.kids) {
                LookButton("Parent controls", Modifier.fillMaxWidth(), Icons.Rounded.Shield, quiet = true, height = 48.dp) { place.gate = "parent" }
                Spacer(Modifier.height(8.dp))
                LookButton("Leave kids mode", Modifier.fillMaxWidth(), Icons.Rounded.Lock, quiet = true, height = 48.dp) { place.gate = "leave" }
            }
            else LookButton("Settings", Modifier.fillMaxWidth(), Icons.Rounded.Settings, quiet = true, height = 48.dp) { CoverPainter.stop(); hub.store.openSettings() }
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
private fun PanelLine(icon: ImageVector, tint: Long?, label: String, count: Int?, on: Boolean, onClick: () -> Unit) =
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = if (on) Look.Plum else Color.Transparent, contentColor = if (on) Color.White else Look.Ink, modifier = Modifier.fillMaxWidth().height(42.dp)) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            val ink = when { on -> Color.White; tint == null -> Look.Accent; Look.dark -> lerp(Color(tint), Color.White, .38f); else -> Color(tint) }
            Icon(icon, null, tint = ink, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(label, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (count != null) Text("$count", fontSize = 14.sp, color = if (on) Color.White.copy(alpha = .8f) else Look.InkSoft)
        }
    }

/** Keeps small hands out of settings. */
@Composable
internal fun GrownUpGate(onDismiss: () -> Unit, action: String = "Leave kids mode", onPass: () -> Unit) {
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
        confirmButton = { LookButton(action, height = 46.dp) { if (typed.toIntOrNull() == a * b) onPass() else wrong = true } },
        dismissButton = { TextButton(onDismiss) { Text("Stay here", fontSize = 15.sp, fontWeight = FontWeight.Bold) } }
    )
}
