package com.harsh.desicrics.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.harsh.desicrics.data.HomeFeedCache
import com.harsh.desicrics.data.MatchRepository
import com.harsh.desicrics.model.TodayFeed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val loading: Boolean = true,
    val feed: TodayFeed = TodayFeed(),
    /** The latest refresh failed; the last feed we got stays on screen. */
    val loadFailed: Boolean = false,
    /** [feed] is one we got, now or on an earlier run; false while nothing has loaded, so an empty feed means nothing. */
    val loaded: Boolean = !loading,
    /** A pull to refresh is on its way. */
    val refreshing: Boolean = false,
) {
    val isEmpty: Boolean get() = feed.mine.isEmpty() && feed.myRecent.isEmpty() && feed.live.isEmpty() && feed.upcoming.isEmpty() && feed.recent.isEmpty()
}

/**
 * Taking over scoring from another phone with its handover code. [matchId] is the match to open once
 * this user is its scorer, kept here so it reaches the screen even if the activity was recreated.
 */
data class TakeOverState(val saving: Boolean = false, val failed: Boolean = false, val matchId: String? = null)

class HomeViewModel(
    private val matchRepository: MatchRepository,
    val currentUid: String?,
    private val cache: HomeFeedCache? = null,
) : ViewModel() {

    private val _takeOver = MutableStateFlow(TakeOverState())
    val takeOver: StateFlow<TakeOverState> = _takeOver

    /** Once this user is the scorer, [TakeOverState.matchId] says which match to open. */
    fun takeOver(code: String) {
        if (_takeOver.value.saving) return
        _takeOver.value = TakeOverState(saving = true)
        viewModelScope.launch {
            val matchId = try {
                matchRepository.takeHandover(code.filter { it.isDigit() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _takeOver.value = TakeOverState(failed = matchId == null, matchId = matchId)
        }
    }

    fun resetTakeOver() {
        _takeOver.value = TakeOverState()
    }

    /** Feeds fetched by a pull to refresh, between the regular polls. */
    private val refreshed = MutableSharedFlow<Result<TodayFeed>>()
    private val refreshing = MutableStateFlow(false)

    /** Fetches the feed now; a failure shows the offline banner straight away. */
    fun refresh() {
        if (refreshing.value) return
        refreshing.value = true
        viewModelScope.launch {
            try {
                refreshed.emit(matchRepository.feed())
            } finally {
                refreshing.value = false
            }
        }
    }

    /**
     * The feed on screen, kept while nobody watches so coming back to Home doesn't start empty. It starts from the
     * feed saved on the last run, so an app opened with no connection still shows the user's matches (#205).
     */
    private var latest = currentUid?.let { cache?.get(it) }?.let { HomeUiState(loading = false, feed = it, loaded = true) } ?: HomeUiState()

    val state: StateFlow<HomeUiState> = flow {
        // Each restart (after more than 5 s away) carries on from the feed already shown.
        emitAll(
            merge(matchRepository.observeFeed(), refreshed)
                // Keep showing the last feed we got if a later refresh fails.
                .scan(latest) { previous, result ->
                    result.fold(
                        onSuccess = { feed ->
                            currentUid?.let { cache?.put(it, feed) }
                            HomeUiState(loading = false, feed = feed, loaded = true)
                        },
                        onFailure = { previous.copy(loading = false, loadFailed = true) },
                    )
                }
                .onEach { latest = it },
        )
    }
        .combine(refreshing) { state, pulling -> state.copy(refreshing = pulling) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), latest)
}
