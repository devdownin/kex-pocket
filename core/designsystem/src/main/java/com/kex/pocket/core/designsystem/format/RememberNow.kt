package com.kex.pocket.core.designsystem.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay

/** L'heure courante, rafraîchie chaque seconde : les échéances s'écoulent sans attendre le serveur. */
@Composable
fun rememberNowEpochMs(): State<Long> = produceState(initialValue = System.currentTimeMillis()) {
    while (true) {
        delay(1_000L)
        value = System.currentTimeMillis()
    }
}
