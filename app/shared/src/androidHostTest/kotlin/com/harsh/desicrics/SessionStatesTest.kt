package com.harsh.desicrics

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.data.AuthUser
import com.harsh.desicrics.data.HomeFeedCache
import com.harsh.desicrics.data.OnboardingProgress
import com.harsh.desicrics.data.ProfileCache
import com.harsh.desicrics.model.TodayFeed
import com.harsh.desicrics.model.UserProfile
import com.harsh.desicrics.session.SessionState
import com.harsh.desicrics.session.sessionStates
import com.russhwolf.settings.SharedPreferencesSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.io.IOException
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** Opening the app signed in: a saved profile shows at once, survives no connection, and a failed load retries itself. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class SessionStatesTest {

    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("session_test", Context.MODE_PRIVATE)
    private val settings = SharedPreferencesSettings(prefs)
    private val cache = ProfileCache(settings)
    private val homeFeed = HomeFeedCache(settings)
    private val user = AuthUser("u1", "Rohan", "rohan@example.com", null, null)
    private val profile = UserProfile("u1", "Rohan Iyer", city = "Mumbai")

    @Before
    fun clear() {
        prefs.edit().clear().commit()
    }

    /** Fails [failures] times, as with no connection, then loads [result]. */
    private fun server(failures: Int, result: UserProfile?): Pair<() -> Int, (String) -> Flow<UserProfile?>> {
        var calls = 0
        return { calls } to { _ ->
            flow {
                calls++
                if (calls <= failures) throw IOException("offline")
                emit(result)
            }
        }
    }

    private fun TestScope.collect(auth: Flow<AuthUser?>, load: (String) -> Flow<UserProfile?>): List<SessionState> {
        val seen = mutableListOf<SessionState>()
        backgroundScope.launch { sessionStates(auth, flowOf(0), load, cache, onSignedOut = homeFeed::clear).collect { seen += it } }
        runCurrent()
        return seen
    }

    @Test
    fun aSavedProfileOpensTheAppWithNoConnectionAndRefreshesWhenItsBack() = runTest {
        cache.put(profile)
        val (calls, load) = server(failures = 3, result = profile.copy(city = "Pune"))
        val seen = collect(flowOf(user), load)
        assertEquals(listOf<SessionState>(SessionState.SignedIn(profile)), seen)
        advanceTimeBy(60_000)
        runCurrent()
        assertFalse(SessionState.Error in seen)
        assertFalse(SessionState.Loading in seen)
        assertEquals(SessionState.SignedIn(profile.copy(city = "Pune")), seen.last())
        assertEquals(4, calls())
        assertEquals("Pune", cache.get("u1")?.city)
    }

    @Test
    fun withNothingSavedAFailureShowsTheErrorThenRecoversByItself() = runTest {
        val (_, load) = server(failures = 1, result = profile)
        val seen = collect(flowOf(user), load)
        assertEquals(listOf(SessionState.Loading, SessionState.Error), seen)
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(SessionState.SignedIn(profile), seen.last())
        assertEquals(profile, cache.get("u1"))
    }

    @Test
    fun anotherAccountsSavedProfileIsntShown() = runTest {
        cache.put(profile.copy(uid = "someone-else"))
        val seen = collect(flowOf(user)) { flowOf(null) }
        assertEquals(listOf(SessionState.Loading, SessionState.NeedsProfile(user)), seen)
    }

    @Test
    fun signingOutForgetsTheSavedProfile() = runTest {
        homeFeed.put("u1", TodayFeed(unreadNotifications = 1))
        val auth = MutableStateFlow<AuthUser?>(user)
        val seen = collect(auth) { flowOf(profile) }
        assertEquals(SessionState.SignedIn(profile), seen.last())
        auth.value = null
        runCurrent()
        assertEquals(SessionState.SignedOut, seen.last())
        assertNull(cache.get("u1"))
        // Home's saved matches go too (#205).
        assertNull(homeFeed.get("u1"))
    }

    @Test
    fun unfinishedOnboardingIsRememberedForItsAccountUntilFinished() {
        OnboardingProgress(settings).apply {
            start("u1")
            saveStep("TEAM")
        }
        // As after the app was closed and opened again.
        val progress = OnboardingProgress(settings)
        assertEquals("u1", progress.unfinished.value)
        assertEquals("TEAM", progress.step)
        progress.start("u1")
        assertEquals("TEAM", progress.step)
        progress.start("u2")
        assertEquals("u2", progress.unfinished.value)
        assertNull(progress.step)
        progress.finish()
        assertNull(OnboardingProgress(settings).unfinished.value)
    }
}
