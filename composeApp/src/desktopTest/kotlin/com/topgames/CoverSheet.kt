package com.topgames.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.VaultGame

@Composable
internal fun CoverSheet(games: List<VaultGame>) = Column {
    games.chunked(10).forEach { row -> Row { row.forEach { g -> Column(Modifier.width(198.dp).padding(3.dp)) { GameCover(g, Modifier.fillMaxWidth().height(112.dp)); Text(g.title, color = Color.White, fontSize = 13.sp, maxLines = 1) } } } }
}
