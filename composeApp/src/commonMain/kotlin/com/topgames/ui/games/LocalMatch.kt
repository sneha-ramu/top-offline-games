package com.topgames.ui.games

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.topgames.core.TopGamesStore
import com.topgames.ui.GameSaveJson
import com.topgames.ui.decodeSavedGame
import kotlinx.serialization.KSerializer

/** Preserve a parked match when a solo result clears the main slot. Keep Levels and Endless separate. */
@Composable
internal fun <T : Any> rememberLocalMatch(
    store: TopGamesStore,
    gameId: String,
    session: Long,
    previous: T?,
    serializer: KSerializer<T>,
    isLocal: (T) -> Boolean,
    hasScore: (T) -> Boolean,
    initial: () -> T
): MutableState<T> {
    val slot = remember(gameId, session) { store.saveSlotFor(gameId) + "__friends" }
    val match = remember(slot, session) {
        val local = previous?.takeIf(isLocal) ?: decodeSavedGame(store.loadGameJson(slot), serializer)?.takeIf(isLocal)
        mutableStateOf(local ?: initial())
    }
    val current = match.value
    LaunchedEffect(slot, session, current) {
        if (hasScore(current)) store.saveGameJson(slot, session, GameSaveJson.encodeToString(serializer, current))
    }
    return match
}
