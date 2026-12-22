package com.harsh.desicrics.ui.social

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.harsh.desicrics.data.CommunityRepository
import com.harsh.desicrics.data.SocialRepository
import com.harsh.desicrics.model.FollowType
import com.harsh.desicrics.model.Notification
import com.harsh.desicrics.model.PlayerPage
import com.harsh.desicrics.model.SearchResults
import com.harsh.desicrics.ui.onboarding.Suggestion
import com.harsh.desicrics.ui.teams.attempt
import kotlinx.coroutines.async
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val results: SearchResults = SearchResults(),
    val searching: Boolean = false,
    /** The last search didn't reach the server, so an empty [results] says nothing about what exists. */
    val failed: Boolean = false,
    /** The player's city, which [suggestions] are from. */
    val city: String = "",
    /**
     * The top teams and players in [city] to follow, shown before anything is typed so Search isn't a blank page
     * (#253). Null while loading; empty with no city, nobody there, or no connection.
     */
    val suggestions: List<Suggestion>? = null,
)

class SearchViewModel(
    private val repository: SocialRepository,
    private val community: CommunityRepository,
    city: String,
    private val myId: String?,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchUiState(city = city.trim()))
    val state: StateFlow<SearchUiState> = _state
    private var job: Job? = null

    init {
        loadSuggestions()
    }

    private fun loadSuggestions() {
        val city = _state.value.city
        if (city.isEmpty()) return _state.update { it.copy(suggestions = emptyList()) }
        viewModelScope.launch {
            val teams = async { attempt { community.teamRankings(city) }.getOrDefault(emptyList()) }
            val players = async { attempt { community.playerRankings(city) }.getOrDefault(emptyList()) }
            // Without the list of follows every button would say Follow; better than none, and a tap still works.
            val follows = async { attempt { repository.follows() }.getOrDefault(emptyList()).map { it.type to it.targetId }.toSet() }
            val following = follows.await()
            val suggestions = teams.await().take(SUGGESTIONS).map {
                Suggestion(FollowType.TEAM, it.team.id, it.team.name, it.team.city, it.team.logoUrl)
            } + players.await().filter { it.player.profileId != myId }.take(SUGGESTIONS).map {
                Suggestion(FollowType.PLAYER, it.player.profileId, it.player.name, it.player.city, it.player.photoUrl)
            }
            _state.update { state -> state.copy(suggestions = suggestions.map { it.copy(following = (it.type to it.id) in following) }) }
        }
    }

    /** Ticks straight away and saves in the background; a failed save unticks it again. */
    fun toggleFollow(suggestion: Suggestion) {
        val following = !suggestion.following
        setFollowing(suggestion, following)
        viewModelScope.launch {
            if (attempt { repository.setFollowing(suggestion.type, suggestion.id, following) }.isFailure) setFollowing(suggestion, !following)
        }
    }

    private fun setFollowing(suggestion: Suggestion, following: Boolean) = _state.update { state ->
        state.copy(suggestions = state.suggestions?.map { if (it.type == suggestion.type && it.id == suggestion.id) it.copy(following = following) else it })
    }

    /** Searches once typing pauses, so each keystroke doesn't hit the server. */
    fun search(query: String) {
        _state.update { it.copy(query = query) }
        job?.cancel()
        if (query.trim().length < 2) {
            _state.update { it.copy(results = SearchResults(), searching = false, failed = false) }
            return
        }
        job = viewModelScope.launch {
            _state.update { it.copy(searching = true, failed = false) }
            delay(300)
            attempt { repository.search(query) }.fold(
                onSuccess = { results -> _state.update { it.copy(results = results, searching = false) } },
                onFailure = { _state.update { it.copy(results = SearchResults(), searching = false, failed = true) } },
            )
        }
    }

    /** Runs the same search again after it failed. */
    fun retry() = search(_state.value.query)

    private companion object {
        const val SUGGESTIONS = 5
    }
}

data class NotificationsUiState(val loading: Boolean = true, val notifications: List<Notification> = emptyList(), val loadFailed: Boolean = false)

/** The inbox. Opening it marks everything read. */
class NotificationsViewModel(private val repository: SocialRepository) : ViewModel() {
    private val _state = MutableStateFlow(NotificationsUiState())
    val state: StateFlow<NotificationsUiState> = _state

    init {
        retry()
    }

    /** Loads the inbox, first time and after a failure. */
    fun retry() {
        _state.update { it.copy(loading = true, loadFailed = false) }
        viewModelScope.launch {
            attempt { repository.notifications() }.fold(
                onSuccess = { list -> _state.update { NotificationsUiState(loading = false, notifications = list) } },
                onFailure = { _state.update { it.copy(loading = false, loadFailed = true) } },
            )
            attempt { repository.markNotificationsRead() }
        }
    }
}

data class PlayerUiState(val loading: Boolean = true, val page: PlayerPage? = null, val loadFailed: Boolean = false, val isMe: Boolean = false)

class PlayerViewModel(
    private val profileId: String,
    private val repository: SocialRepository,
    myId: String?,
) : ViewModel() {
    private val _state = MutableStateFlow(PlayerUiState(isMe = profileId == myId))
    val state: StateFlow<PlayerUiState> = _state

    init {
        retry()
    }

    /** Loads the page, first time and after a failure. */
    fun retry() {
        _state.update { it.copy(loading = true, loadFailed = false) }
        viewModelScope.launch {
            attempt { repository.playerPage(profileId) }.fold(
                onSuccess = { page -> _state.update { it.copy(loading = false, page = page) } },
                onFailure = { _state.update { it.copy(loading = false, loadFailed = true) } },
            )
        }
    }

    /** Flips straight away and puts it back if the server says no. */
    fun toggleFollow() {
        val page = _state.value.page ?: return
        val following = !page.following
        val followers = page.followers + if (following) 1 else -1
        _state.update { it.copy(page = page.copy(following = following, followers = followers)) }
        viewModelScope.launch {
            if (attempt { repository.setFollowing(FollowType.PLAYER, profileId, following) }.isFailure) {
                _state.update { it.copy(page = page) }
            }
        }
    }
}
