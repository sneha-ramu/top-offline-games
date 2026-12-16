package com.topgames.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.topgames.core.VaultGame

/** The covers of the quick arcade games in one picture, the size they have in the list. */
@Composable
internal fun ArcadeCoverRow(games: List<VaultGame>) = Column { games.chunked(3).forEach { row -> Row { row.forEach { g -> GameCover(g, Modifier.padding(4.dp).width(192.dp).height(125.dp)) } } } }
