package com.harsh.desicrics.ui.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.harsh.desicrics.data.CommunityRepository
import com.harsh.desicrics.data.OnboardingProgress
import com.harsh.desicrics.data.SocialRepository
import com.harsh.desicrics.data.TeamRepository
import com.harsh.desicrics.model.FollowType
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.ui.teams.attempt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The onboarding steps in order. The first three build the profile, which is saved on leaving [GAME]; the
 * rest need it and can each be skipped, as can [CITY]. [CLAIM] and [NOTIFY] only show when they have something
 * to offer, both known before the count is shown. [FOLLOW] always shows, even with nothing nearby to suggest,
 * so the count never changes partway through (#151); with the city skipped it asks for it there (#184).
 */
enum class OnboardingStep { ABOUT, CITY, GAME, PHOTO, CLAIM, TEAM, FOLLOW, NOTIFY }

/** Something to follow in the player's city, and whether they've ticked it. */
data class Suggestion(val type: FollowType, val id: String, val name: String, val subtitle: String, val photoUrl: String?, val following: Boolean = false)

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.ABOUT,
    /** Placeholders a team made with this player's verified number; null until checked. */
    val claimable: List<PlayerSummary>? = null,
    val claimed: PlayerSummary? = null,
    val claimFailed: Boolean = false,
    /** The team an invite link the app was opened with is for, named on the team step (#254). */
    val invitedTo: String? = null,
    /** The name of the team joined or created here, shown as done on the team step. */
    val teamName: String? = null,
    /** The team code was wrong. */
    val teamFailed: Boolean = false,
    /** Creating a team failed, usually for want of a connection. */
    val createFailed: Boolean = false,
    /** What the player typed to find their team, and the teams it matches; null until searched. */
    val teamQuery: String = "",
    val teamResults: List<TeamSummary>? = null,
    val searchingTeams: Boolean = false,
    /** The team search didn't reach the server, so no results doesn't mean there's no such team. */
    val teamSearchFailed: Boolean = false,
    /** Teams asked to join here, waiting for an admin. */
    val requestedTeams: Set<String> = emptySet(),
    /** Asking to join failed, usually for want of a connection. */
    val requestFailed: Boolean = false,
    /** Teams and players in the player's city; null until loaded for [suggestionsCity]. */
    val suggestions: List<Suggestion>? = null,
    val suggestionsCity: String? = null,
    /** Notification permission still needs asking; set by the screen, which knows the platform. */
    val needsNotifications: Boolean = true,
    val working: Boolean = false,
    val finished: Boolean = false,
) {
    /** The steps this player will see, so the header can count them. */
    val steps: List<OnboardingStep>
        get() = OnboardingStep.entries.filter { step ->
            when (step) {
                // Unknown counts as shown; the header waits for it before counting (see [stepsKnown]).
                OnboardingStep.CLAIM -> claimable == null || claimable.isNotEmpty() || claimed != null
                OnboardingStep.NOTIFY -> needsNotifications
                else -> true
            }
        }

    /** Whether [steps] is settled, so the header can show a count that won't change. */
    val stepsKnown: Boolean get() = claimable != null
}

/**
 * Everything onboarding does after the profile form: claiming past matches, joining a team, following
 * people nearby. The profile itself is saved through [com.harsh.desicrics.ui.profile.EditProfileViewModel].
 */
class OnboardingViewModel(
    private val teams: TeamRepository,
    private val social: SocialRepository,
    private val community: CommunityRepository,
    private val savedState: SavedStateHandle,
    private val progress: OnboardingProgress,
) : ViewModel() {

    // Where they'd got to comes back after the system recreates the screen or kills the app in the
    // background (a photo picker, a rotation on some phones). After the app was closed, the steps after the
    // profile pick up where they were left (#77); before it's saved, onboarding starts over at step 1.
    private val _state = MutableStateFlow(
        OnboardingUiState(
            step = savedState.get<String>(KEY_STEP)?.toStep()
                ?: progress.step?.toStep()?.takeIf { it > OnboardingStep.GAME }
                ?: OnboardingStep.ABOUT,
            teamName = savedState[KEY_TEAM_NAME],
        ),
    )
    val state: StateFlow<OnboardingUiState> = _state

    init {
        viewModelScope.launch {
            _state.map { it.step to it.teamName }.distinctUntilChanged().collect { (step, teamName) ->
                savedState[KEY_STEP] = step.name
                savedState[KEY_TEAM_NAME] = teamName
                progress.saveStep(step.name)
            }
        }
        // Only needs the verified number on the sign-in, not a profile, so it can load straight away.
        viewModelScope.launch {
            val found = runCatching { teams.claimable() }.getOrDefault(emptyList())
            _state.update { it.copy(claimable = found).onAShownStep() }
        }
    }

    /**
     * Onboarding resumed on a step that no longer shows, such as Claim after the claim went through but
     * before Continue (it isn't kept): on to the next step that does, so the count and Back stay right (#214).
     */
    private fun OnboardingUiState.onAShownStep(): OnboardingUiState =
        if (step in steps) this else steps.firstOrNull { it > step }?.let { copy(step = it) } ?: this

    private var invitedCode: String? = null

    /** Looks up the team [code], from an invite link, lets into; a failed lookup just leaves the code. */
    fun lookUpInvite(code: String?) {
        if (code == null || code == invitedCode) return
        invitedCode = code
        viewModelScope.launch {
            val name = attempt { teams.teamForJoinCode(code) }.getOrNull()?.name ?: return@launch
            _state.update { it.copy(invitedTo = name) }
        }
    }

    fun setNeedsNotifications(needed: Boolean) = _state.update { it.copy(needsNotifications = needed) }

    /** Called once the profile is saved, with the city it was saved with. */
    fun loadSuggestions(city: String) {
        val trimmed = city.trim()
        if (trimmed == _state.value.suggestionsCity) return
        _state.update { it.copy(suggestionsCity = trimmed, suggestions = if (trimmed.isEmpty()) emptyList() else null) }
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val teamsNearby = async { runCatching { community.teamRankings(trimmed) }.getOrDefault(emptyList()) }
            val playersNearby = async { runCatching { community.playerRankings(trimmed) }.getOrDefault(emptyList()) }
            val suggestions = teamsNearby.await().take(SUGGESTIONS).map {
                Suggestion(FollowType.TEAM, it.team.id, it.team.name, it.team.city, it.team.logoUrl)
            } + playersNearby.await().take(SUGGESTIONS).map {
                Suggestion(FollowType.PLAYER, it.player.profileId, it.player.name, it.player.city, it.player.photoUrl)
            }
            _state.update { if (it.suggestionsCity == trimmed) it.copy(suggestions = suggestions) else it }
        }
    }

    fun goTo(step: OnboardingStep) = _state.update { it.copy(step = step) }

    /** Moves to the next step this player sees, or finishes after the last. */
    fun next() = _state.update { state ->
        // By order rather than position, so a step resumed after it stopped being shown still moves on.
        val after = state.steps.firstOrNull { it > state.step }
        if (after == null) state.copy(finished = true) else state.copy(step = after)
    }

    fun back() = _state.update { state ->
        state.steps.lastOrNull { it < state.step }?.let { state.copy(step = it) } ?: state
    }

    fun claim(profileId: String) = claimWith { teams.claim(profileId) }

    fun claimByCode(code: String) = claimWith { teams.claimByCode(code) }

    private fun claimWith(call: suspend () -> PlayerSummary) = work(onFailure = { it.copy(claimFailed = true) }) {
        val player = call()
        _state.update { it.copy(claimed = player, claimFailed = false) }
    }

    private var searchJob: Job? = null

    /** Searches as the player types, waiting briefly so each keystroke doesn't hit the server. */
    fun searchTeams(query: String) {
        _state.update { it.copy(teamQuery = query) }
        searchJob?.cancel()
        if (query.trim().length < MIN_QUERY) {
            _state.update { it.copy(teamResults = null, searchingTeams = false, teamSearchFailed = false) }
            return
        }
        searchJob = viewModelScope.launch {
            _state.update { it.copy(searchingTeams = true, teamSearchFailed = false) }
            delay(SEARCH_DELAY_MS)
            val result = attempt { teams.searchTeams(query.trim()) }
            _state.update { it.copy(teamResults = result.getOrDefault(emptyList()), searchingTeams = false, teamSearchFailed = result.isFailure) }
        }
    }

    /** Asks the team's admins to let this player in. */
    fun askToJoin(teamId: String) {
        if (teamId in _state.value.requestedTeams) return
        work(onFailure = { it.copy(requestFailed = true) }) {
            teams.requestToJoin(teamId)
            _state.update { it.copy(requestedTeams = it.requestedTeams + teamId) }
        }
    }

    /** Takes back a request to join; the screen asks first, so a stray tap on "Requested" doesn't (#107). */
    fun withdrawJoinRequest(teamId: String) {
        if (teamId !in _state.value.requestedTeams) return
        work(onFailure = { it.copy(requestFailed = true) }) {
            teams.cancelJoinRequest(teamId)
            _state.update { it.copy(requestedTeams = it.requestedTeams - teamId) }
        }
    }

    fun join(code: String, onJoined: () -> Unit = {}) = work(onFailure = { it.copy(teamFailed = true) }) {
        val team = teams.join(code)
        _state.update { it.copy(teamName = team.name) }
        onJoined()
    }

    fun createTeam(name: String, city: String) = work(onFailure = { it.copy(createFailed = true) }) {
        val team = teams.create(name.trim(), city.trim())
        _state.update { it.copy(teamName = team.name) }
    }

    /** Ticks straight away and saves in the background; a failed save unticks it again. */
    fun toggleFollow(suggestion: Suggestion) {
        val following = !suggestion.following
        setFollowing(suggestion, following)
        viewModelScope.launch {
            try {
                social.setFollowing(suggestion.type, suggestion.id, following)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setFollowing(suggestion, !following)
            }
        }
    }

    private fun setFollowing(suggestion: Suggestion, following: Boolean) = _state.update { state ->
        state.copy(suggestions = state.suggestions?.map { if (it.type == suggestion.type && it.id == suggestion.id) it.copy(following = following) else it })
    }

    private fun work(onFailure: (OnboardingUiState) -> OnboardingUiState, block: suspend () -> Unit) {
        if (_state.value.working) return
        _state.update { it.copy(working = true, claimFailed = false, teamFailed = false, createFailed = false, requestFailed = false) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update(onFailure)
            } finally {
                _state.update { it.copy(working = false) }
            }
        }
    }

    private companion object {
        const val SUGGESTIONS = 4
        const val MIN_QUERY = 2
        const val SEARCH_DELAY_MS = 300L
    }
}

private fun String.toStep() = OnboardingStep.entries.firstOrNull { it.name == this }

private const val KEY_STEP = "onboarding.step"
private const val KEY_TEAM_NAME = "onboarding.teamName"
