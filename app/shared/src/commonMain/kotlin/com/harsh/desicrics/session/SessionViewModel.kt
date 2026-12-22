package com.harsh.desicrics.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.harsh.desicrics.data.AuthRepository
import com.harsh.desicrics.data.AuthUser
import com.harsh.desicrics.data.OnboardingProgress
import com.harsh.desicrics.data.HomeFeedCache
import com.harsh.desicrics.data.TeamsCache
import com.harsh.desicrics.data.ProfileCache
import com.harsh.desicrics.data.SignOut
import com.harsh.desicrics.model.UserProfile
import com.harsh.desicrics.data.UserRepository
import com.harsh.desicrics.data.api.DesiCricsApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SessionState {
    data object Loading : SessionState
    data object SignedOut : SessionState
    /** Signed in with Firebase but hasn't created a cricket profile yet. */
    data class NeedsProfile(val user: AuthUser) : SessionState
    data class SignedIn(val profile: UserProfile) : SessionState
    /** Signed in, but the profile couldn't be loaded and none was saved on the phone (usually no connection). */
    data object Error : SessionState
}

class SessionViewModel(
    authRepository: AuthRepository,
    userRepository: UserRepository,
    api: DesiCricsApi,
    profileCache: ProfileCache,
    private val onboarding: OnboardingProgress,
    private val leave: SignOut,
    homeFeedCache: HomeFeedCache,
    teamsCache: TeamsCache,
) : ViewModel() {

    init {
        // Starts a sleeping server waking while the splash and sign-in play, instead of on the first real request.
        viewModelScope.launch { api.wakeUp() }
    }

    private val retries = MutableStateFlow(0)

    /**
     * Shared for as long as the app runs, not just while the screen is watching: restarting it each time the
     * app came back from the background reloaded the profile and threw away every open screen (#73).
     */
    val state: StateFlow<SessionState> = sessionStates(authRepository.authState, retries, userRepository::observeProfile, profileCache, onSignedOut = { homeFeedCache.clear(); teamsCache.clear() })
        .onEach {
            when (it) {
                is SessionState.NeedsProfile -> onboarding.start(it.user.uid)
                // Signed out partway (the first step offers another account): if this account finishes
                // onboarding elsewhere, signing back in here mustn't send it through onboarding again.
                SessionState.SignedOut -> onboarding.finish()
                else -> Unit
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SessionState.Loading)

    /** The account whose onboarding was started and not finished; the app goes back to it until it is. */
    val unfinishedOnboarding: StateFlow<String?> = onboarding.unfinished

    fun finishOnboarding() = onboarding.finish()

    fun retry() = retries.update { it + 1 }

    fun signOut() {
        viewModelScope.launch { leave.signOut() }
    }
}

/**
 * The session for whoever is signed in. A profile saved on the phone shows at once while the server's copy
 * loads; if the server can't be reached, that saved profile stays and the load is retried until it works (#78).
 * Only with nothing saved does a failure show [SessionState.Error], and that retries by itself too.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun sessionStates(
    authState: Flow<AuthUser?>,
    retries: Flow<Int>,
    loadProfile: (uid: String) -> Flow<UserProfile?>,
    cache: ProfileCache,
    retryDelayMs: (attempt: Long) -> Long = ::retryDelayMs,
    /** Forgets anything else kept on the phone for the user who signed out. */
    onSignedOut: () -> Unit = {},
): Flow<SessionState> = combine(authState, retries) { user, _ -> user }
    .flatMapLatest { user ->
        if (user == null) {
            cache.clear()
            onSignedOut()
            flowOf<SessionState>(SessionState.SignedOut)
        } else {
            flow<SessionState> {
                var showing = cache.get(user.uid)
                emit(showing?.let { SessionState.SignedIn(it) } ?: SessionState.Loading)
                val loaded = loadProfile(user.uid)
                    .map<UserProfile?, SessionState> { profile ->
                        showing = profile
                        if (profile == null) {
                            cache.clear()
                            SessionState.NeedsProfile(user)
                        } else {
                            cache.put(profile)
                            SessionState.SignedIn(profile)
                        }
                    }
                    .retryWhen { e, attempt ->
                        println("DesiCrics: couldn't load the profile: $e")
                        if (showing == null) emit(SessionState.Error)
                        delay(retryDelayMs(attempt))
                        true
                    }
                emitAll(loaded)
            }
        }
    }

/** 2, 4, 8 seconds, then every 10, so the app recovers soon after the connection comes back. */
private fun retryDelayMs(attempt: Long): Long = (2_000L shl attempt.coerceAtMost(3).toInt()).coerceAtMost(10_000L)
