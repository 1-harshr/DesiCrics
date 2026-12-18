package com.harsh.desicrics.util

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest

/**
 * Runs [feed] only while something collects this state, i.e. while its screen is on show: screens collect
 * with `collectAsStateWithLifecycle`, which stops when the app goes to the background, and a screen behind
 * another in the back stack isn't composed. The feed stops [grace] after the last collector goes, so turning
 * the phone doesn't drop the connection, and starts again from the top (a fresh fetch, then live) when the
 * screen comes back.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun <T> MutableStateFlow<*>.whileWatched(grace: Duration = 5.seconds, feed: () -> Flow<T>): Flow<T> =
    subscriptionCount
        .map { it > 0 }
        .distinctUntilChanged()
        .transformLatest { watched ->
            if (!watched) delay(grace)
            emit(watched)
        }
        .distinctUntilChanged()
        .flatMapLatest { watched -> if (watched) feed() else emptyFlow() }
