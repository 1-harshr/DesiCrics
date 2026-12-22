package com.harsh.desicrics.ui.teams

import com.harsh.desicrics.model.TeamInsights
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.harsh.desicrics.data.SocialRepository
import com.harsh.desicrics.data.TeamRepository
import com.harsh.desicrics.data.TeamsCache
import com.harsh.desicrics.data.api.ApiException
import io.ktor.http.HttpStatusCode
import com.harsh.desicrics.model.FollowType
import com.harsh.desicrics.model.HeadToHead
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.SavedTeam
import com.harsh.desicrics.model.TeamRole
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.ui.components.PhotoAvatar
import com.harsh.desicrics.ui.components.publicCodeIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Runs [block], returning failures instead of throwing them; cancellation still propagates. */
internal suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

/**
 * Why the server turned a request down ("Make someone else an admin first"), worth showing as it is; null
 * when the request never got an answer or the server itself failed, where the connection message fits.
 */
internal fun Throwable.refusal(): String? = (this as? ApiException)?.takeIf { it.status.value in 400..499 }?.message

/** The server answered that what was asked for isn't there (404), rather than not answering. */
internal fun Throwable?.isNotFound(): Boolean = (this as? ApiException)?.status == HttpStatusCode.NotFound

data class TeamsUiState(
    val loading: Boolean = true,
    val teams: List<TeamSummary> = emptyList(),
    /** Teams the user has asked to join, waiting on an admin. */
    val requested: List<TeamSummary> = emptyList(),
    val loadFailed: Boolean = false,
    /**
     * The user's teams didn't load, so [teams] are the ones kept on the phone from last time (#242). The
     * screen says it's offline rather than that they didn't load.
     */
    val stale: Boolean = false,
    /** A create or join is in flight. */
    val saving: Boolean = false,
    val joinFailed: Boolean = false,
    val actionFailed: Boolean = false,
    /**
     * The team just created, joined or found by its code, for the screen to open. Kept here rather than
     * passed to a callback, so it still reaches the screen when the activity was recreated while saving.
     */
    val opened: String? = null,
    /** Filters both lists, by name or code. */
    val query: String = "",
    /** Every team (or those matching [query]) as the server pages them, the caller's own included. */
    val browsed: List<TeamSummary> = emptyList(),
    val browsing: Boolean = true,
    /** The server has no more pages. */
    val browsedAll: Boolean = false,
    val browseFailed: Boolean = false,
) {
    /** The caller's teams that match the search. */
    val mine: List<TeamSummary>
        get() = query.trim().takeIf { it.isNotEmpty() }?.let { q -> teams.filter { it.name.contains(q, ignoreCase = true) || it.code == q } } ?: teams

    /** The teams the caller is waiting on that match the search. */
    val waiting: List<TeamSummary>
        get() = query.trim().takeIf { it.isNotEmpty() }?.let { q -> requested.filter { it.name.contains(q, ignoreCase = true) || it.code == q } } ?: requested

    /** Everyone else's, which the caller can open to follow or ask to join. */
    val others: List<TeamSummary>
        get() {
            val ids = (teams + requested).map { it.id }.toSet()
            return browsed.filter { it.id !in ids }
        }
}

class TeamsViewModel(
    private val repository: TeamRepository,
    /** Keeps the user's teams for when they open Teams with no connection; see [TeamsCache]. */
    private val cache: TeamsCache? = null,
    private val uid: String? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(TeamsUiState())
    val state: StateFlow<TeamsUiState> = _state
    private var browseJob: Job? = null

    /** The screen calls this each time it comes into view, the first time included. */
    fun refresh() {
        // After a failure, Retry shows a spinner on its button until the answer is back.
        _state.update { if (it.loadFailed) it.copy(loading = true) else it }
        viewModelScope.launch {
            attempt { repository.myTeams() }.fold(
                onSuccess = { teams ->
                    if (uid != null) cache?.put(uid, teams)
                    _state.update { it.copy(loading = false, teams = teams, loadFailed = false, stale = false) }
                },
                onFailure = {
                    // The teams already on screen, or else those kept from last time, stand in until it's back.
                    val kept = _state.value.teams.takeIf { it.isNotEmpty() } ?: uid?.let { cache?.get(it) }.orEmpty()
                    _state.update {
                        if (kept.isEmpty()) it.copy(loading = false, loadFailed = true, stale = false)
                        else it.copy(loading = false, teams = kept, loadFailed = false, stale = true)
                    }
                },
            )
        }
        viewModelScope.launch {
            attempt { repository.requestedTeams() }.getOrNull()?.let { requested -> _state.update { it.copy(requested = requested) } }
        }
        browse(reset = true)
    }

    /** Searches as the user types, waiting briefly so each keystroke doesn't hit the server. */
    fun search(query: String) {
        _state.update { it.copy(query = query) }
        browse(reset = true, wait = true)
    }

    /** The next page, when the list scrolls to its end. */
    fun loadMore() {
        val s = _state.value
        if (s.browsing || s.browsedAll || s.browseFailed) return
        browse(reset = false)
    }

    fun retryBrowse() = browse(reset = _state.value.browsed.isEmpty())

    private fun browse(reset: Boolean, wait: Boolean = false) {
        if (reset) browseJob?.cancel()
        _state.update { it.copy(browsing = true, browseFailed = false) }
        browseJob = viewModelScope.launch {
            if (wait) delay(300)
            val offset = if (reset) 0 else _state.value.browsed.size
            attempt { repository.browse(_state.value.query, offset) }.fold(
                onSuccess = { page ->
                    _state.update {
                        it.copy(browsed = if (reset) page else it.browsed + page, browsing = false, browsedAll = page.isEmpty())
                    }
                },
                onFailure = { _state.update { it.copy(browsing = false, browseFailed = true) } },
            )
        }
    }

    fun create(name: String, city: String) = save(joining = false) { repository.create(name, city) }

    /**
     * An invite code joins straight away. A team's public code is on its page for anyone to see, so it only
     * finds the team, to open it where the caller can ask to join. Either way [TeamsUiState.opened] says
     * which team to open.
     */
    fun join(code: String) {
        val publicCode = publicCodeIn(code)
        if (publicCode == null) {
            save(joining = true) { repository.join(code) }
            return
        }
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, joinFailed = false, actionFailed = false) }
        viewModelScope.launch {
            val teamId = attempt { repository.teamIdByCode(publicCode) }.getOrNull()
            _state.update { it.copy(saving = false, joinFailed = teamId == null, opened = teamId) }
        }
    }

    fun clearErrors() = _state.update { it.copy(joinFailed = false, actionFailed = false) }

    /** The screen has opened [TeamsUiState.opened]. */
    fun teamOpened() = _state.update { it.copy(opened = null) }

    private fun save(joining: Boolean, call: suspend () -> SavedTeam) {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, joinFailed = false, actionFailed = false) }
        viewModelScope.launch {
            val result = attempt { call() }
            _state.update {
                it.copy(saving = false, joinFailed = joining && result.isFailure, actionFailed = !joining && result.isFailure, opened = result.getOrNull()?.id)
            }
            if (result.isSuccess) refresh()
        }
    }
}

data class TeamUiState(
    /** The signed-in user's profile ID, to tell their own row and role apart. */
    val myId: String? = null,
    val loading: Boolean = true,
    val team: SavedTeam? = null,
    val loadFailed: Boolean = false,
    /** The server has no such team: it was deleted, say when its last member left. Trying again won't help. */
    val notFound: Boolean = false,
    /** A pull-to-refresh is reloading the team already on screen. */
    val refreshing: Boolean = false,
    val saving: Boolean = false,
    val actionFailed: Boolean = false,
    /** The server's reason the last action failed, if it gave one; see [refusal]. */
    val actionError: String? = null,
    val searchQuery: String = "",
    val searchResults: List<PlayerSummary> = emptyList(),
    val searching: Boolean = false,
    /** The player search didn't reach the server, so no results doesn't mean nobody matches. */
    val searchFailed: Boolean = false,
    /** Players added from search whose add is still on its way, so their row shows added straight away. */
    val adding: Set<String> = emptySet(),
    /** A new player ("Not on the app?") is being added. */
    val addingPlaceholder: Boolean = false,
    /**
     * How many new players have gone in. The add sheet clears its name and number when this goes up, so a
     * refused add keeps what was typed for correcting.
     */
    val placeholdersAdded: Int = 0,
    /**
     * The new player's name, without a number, matches someone already in the team. Nothing was sent; the
     * sheet asks whether it's a second player of that name.
     */
    val sameName: String? = null,
    /** The caller's other teams, to compare records against. */
    val otherTeams: List<TeamSummary> = emptyList(),
    val headToHead: HeadToHead? = null,
    /** The last record picked didn't load; picking it again retries. */
    val headToHeadFailed: Boolean = false,
    /** The organiser view, loaded for admins only. */
    val insights: TeamInsights? = null,
    /** Null until known. */
    val following: Boolean? = null,
) {
    val myRole: TeamRole? get() = team?.roleOf(myId)
    val isAdmin: Boolean get() = myRole == TeamRole.ADMIN

    private val isOnlyAdmin: Boolean
        get() = isAdmin && team != null && team.members.count { it.role == TeamRole.ADMIN } == 1

    /** Others who could run the team; placeholders can't sign in, so they don't count. */
    private val anyoneElse: Boolean
        get() = team?.members.orEmpty().any { it.player.profileId != myId && !it.player.isPlaceholder }

    /** The only admin, with others in the team: the server won't let them leave until someone else is one. */
    val mustHandOver: Boolean get() = isOnlyAdmin && anyoneElse

    /** Nobody else with an account is in the team and nothing names it, so leaving deletes it. */
    val leaveDeletesTeam: Boolean get() = isOnlyAdmin && !anyoneElse && team?.inUse != true

    /**
     * Nobody else with an account is in the team, but it has matches or tournaments, so it can't be deleted
     * and the server won't let its only admin leave until someone joins and is made an admin.
     */
    val leaveNeedsAdmin: Boolean get() = isOnlyAdmin && !anyoneElse && team?.inUse == true
}

class TeamViewModel(
    private val teamId: String,
    private val repository: TeamRepository,
    private val social: SocialRepository,
    /** The signed-in user's profile ID. */
    val myId: String?,
) : ViewModel() {

    private val _state = MutableStateFlow(TeamUiState(myId = myId))
    val state: StateFlow<TeamUiState> = _state

    private var searchJob: Job? = null

    /** Adds run one after another, so an admin can tap through a whole squad without waiting on each. */
    private val adds = Mutex()

    init {
        load()
    }

    /** Loads the team again after it failed to load. */
    fun retry() = load()

    /**
     * Reloads the team on screen, to pick up someone who joined with the code since (#239): when the page
     * comes back into view, after the invite sheet closes, and on a pull ([pulled] shows the spinner). Quiet:
     * a failure keeps what's shown, and it waits for nothing the admin is doing.
     */
    fun refresh(pulled: Boolean = false) {
        val s = _state.value
        if (s.team == null) {
            if (!s.loading && !s.notFound) load()
            return
        }
        if (s.saving || s.addingPlaceholder || s.adding.isNotEmpty()) return
        if (pulled) _state.update { it.copy(refreshing = true) }
        val shown = s.team
        viewModelScope.launch {
            val team = attempt { repository.team(teamId) }
            _state.update { current ->
                val fresh = team.getOrNull()
                when {
                    // The team went while it was open.
                    team.exceptionOrNull().isNotFound() -> current.copy(refreshing = false, team = null, notFound = true)
                    // Something the admin did in the meantime (in flight, or done and shown) has its own, newer team.
                    fresh == null || current.saving || current.team !== shown -> current.copy(refreshing = false)
                    else -> current.copy(refreshing = false, team = fresh)
                }
            }
            if (team.isSuccess && _state.value.isAdmin) {
                attempt { repository.insights(teamId) }.getOrNull()?.let { insights -> _state.update { it.copy(insights = insights) } }
            }
        }
    }

    private fun load() {
        _state.update { it.copy(loading = true, loadFailed = false, notFound = false) }
        viewModelScope.launch {
            attempt { repository.team(teamId) }.fold(
                onSuccess = { team -> show(team) },
                onFailure = { e -> _state.update { it.copy(loading = false, loadFailed = true, notFound = e.isNotFound()) } },
            )
            if (_state.value.isAdmin) {
                attempt { repository.insights(teamId) }.getOrNull()?.let { insights -> _state.update { it.copy(insights = insights) } }
            }
            attempt { repository.myTeams() }.getOrNull()?.let { teams ->
                _state.update { it.copy(otherTeams = teams.filter { team -> team.id != teamId }) }
            }
            // If the follows don't load, show Follow anyway rather than no button; following twice is harmless.
            val follows = attempt { social.follows() }.getOrDefault(emptyList())
            _state.update { it.copy(following = follows.any { f -> f.type == FollowType.TEAM && f.targetId == teamId }) }
        }
    }

    /** Searches as the admin types, waiting briefly so each keystroke doesn't hit the server. */
    fun search(query: String) {
        _state.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _state.update { it.copy(searchResults = emptyList(), searching = false, searchFailed = false) }
            return
        }
        searchJob = viewModelScope.launch {
            _state.update { it.copy(searching = true, searchFailed = false) }
            delay(300)
            val result = attempt { repository.search(query) }
            _state.update { it.copy(searchResults = result.getOrDefault(emptyList()), searching = false, searchFailed = result.isFailure) }
        }
    }

    fun addPlayer(profileId: String) {
        _state.update { it.copy(adding = it.adding + profileId) }
        queueAdd { repository.addPlayer(teamId, profileId) }.invokeOnCompletion { _state.update { it.copy(adding = it.adding - profileId) } }
    }

    /**
     * Adds someone who isn't on the app. Without a number, a name already in the team is likely the same
     * person, so it's held back for the admin to confirm ([TeamUiState.sameName]) and sent again with
     * [sameNameOk] if it's someone else.
     */
    fun addPlaceholder(name: String, phone: String, sameNameOk: Boolean = false) {
        val s = _state.value
        if (s.addingPlaceholder) return
        val trimmed = name.trim()
        val taken = s.team?.members.orEmpty().any { it.player.name.trim().equals(trimmed, ignoreCase = true) }
        if (!sameNameOk && phone.isBlank() && taken) {
            _state.update { it.copy(sameName = trimmed, actionFailed = false, actionError = null) }
            return
        }
        _state.update { it.copy(addingPlaceholder = true, sameName = null, actionFailed = false, actionError = null) }
        queueAdd(
            onSuccess = { it.copy(placeholdersAdded = it.placeholdersAdded + 1) },
            // Someone of that name joined since the team was loaded (another admin, say): ask, as above.
            onRefused = { e, s -> s.copy(sameName = trimmed).takeIf { !sameNameOk && phone.isBlank() && (e as? ApiException)?.status == HttpStatusCode.Conflict } },
        ) { repository.addPlaceholder(teamId, name, phone, sameNameOk) }
            .invokeOnCompletion { _state.update { it.copy(addingPlaceholder = false) } }
    }

    /**
     * Like [act], but queued rather than dropped while another add runs, and the search stays as it was.
     * [onRefused] may turn a failure into a state of its own instead of an error; null shows the error.
     */
    private fun queueAdd(
        onSuccess: (TeamUiState) -> TeamUiState = { it },
        onRefused: (Throwable, TeamUiState) -> TeamUiState? = { _, _ -> null },
        call: suspend () -> SavedTeam,
    ) = viewModelScope.launch {
        adds.withLock {
            attempt { call() }.fold(
                onSuccess = { team -> _state.update { onSuccess(it.copy(team = team, actionFailed = false, actionError = null)) } },
                onFailure = { e -> _state.update { onRefused(e, it) ?: it.copy(actionFailed = true, actionError = e.refusal()) } },
            )
        }
    }

    fun setRole(profileId: String, role: TeamRole) = act { repository.setRole(teamId, profileId, role) }

    fun remove(profileId: String) = act { repository.remove(teamId, profileId) }

    fun rename(name: String, city: String) = act { repository.rename(teamId, name, city) }

    fun newJoinCode() = act { repository.newJoinCode(teamId) }

    /** For someone outside the team: asks its admins to let them in. */
    fun askToJoin() = act { repository.requestToJoin(teamId) }

    /** Takes back a request to join; the screen asks first. */
    fun withdrawJoinRequest() = act { repository.cancelJoinRequest(teamId) }

    fun acceptJoinRequest(profileId: String) = act { repository.acceptJoinRequest(teamId, profileId) }

    fun declineJoinRequest(profileId: String) = act { repository.declineJoinRequest(teamId, profileId) }

    fun uploadLogo(jpeg: ByteArray) = act { repository.uploadLogo(teamId, jpeg) }

    /** Calls [onLeft] once the caller is out of the team. */
    fun leave(onLeft: () -> Unit) {
        val me = myId ?: return
        viewModelScope.launch {
            _state.update { it.copy(saving = true, actionFailed = false, actionError = null) }
            val left = attempt { repository.leave(teamId, me) }
            _state.update { it.copy(saving = false, actionFailed = left.isFailure, actionError = left.exceptionOrNull()?.refusal()) }
            if (left.isSuccess) onLeft()
        }
    }

    fun compareWith(otherId: String) {
        _state.update { it.copy(headToHeadFailed = false) }
        viewModelScope.launch {
            attempt { repository.headToHead(teamId, otherId) }.fold(
                onSuccess = { h2h -> _state.update { it.copy(headToHead = h2h) } },
                onFailure = { _state.update { it.copy(headToHead = null, headToHeadFailed = true) } },
            )
        }
    }

    fun joinLink(code: String): String = repository.joinLink(code)

    /** Flips straight away and puts it back if the server says no. */
    fun toggleFollow() {
        val was = _state.value.following ?: return
        _state.update { it.copy(following = !was) }
        viewModelScope.launch {
            if (attempt { social.setFollowing(FollowType.TEAM, teamId, !was) }.isFailure) _state.update { it.copy(following = was) }
        }
    }

    fun clearError() = _state.update { it.copy(actionFailed = false, actionError = null, sameName = null) }

    private fun act(call: suspend () -> SavedTeam) {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, actionFailed = false, actionError = null) }
        viewModelScope.launch {
            attempt { call() }.fold(
                onSuccess = { show(it) },
                onFailure = { e -> _state.update { it.copy(saving = false, actionFailed = true, actionError = e.refusal()) } },
            )
        }
    }

    private fun show(team: SavedTeam) = _state.update {
        it.copy(loading = false, team = team, saving = false, loadFailed = false, searchQuery = "", searchResults = emptyList())
    }
}
