package com.harsh.desicrics

import android.content.Context
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.data.Analytics
import com.harsh.desicrics.data.TeamRepository
import com.harsh.desicrics.data.TeamsCache
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.ui.teams.TeamsUiState
import com.harsh.desicrics.ui.teams.TeamsViewModel
import com.russhwolf.settings.SharedPreferencesSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.runner.RunWith
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Teams opened with no connection shows the user's own teams from last time, and one message (#242). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class TeamsOfflineTest {

    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("teams_test", Context.MODE_PRIVATE)
    private val cache = TeamsCache(SharedPreferencesSettings(prefs))

    /** Every view model a test makes, cleared before Main is reset so none of their work runs into the next test. */
    private val store = ViewModelStore()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        prefs.edit().clear().commit()
    }

    @AfterTest
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    private val mine = listOf(TeamSummary("t1", "Strikers", "Pune", 5))

    @Volatile private var offline = false

    private fun viewModel(uid: String = "me"): TeamsViewModel {
        val http = HttpClient(MockEngine { request ->
            when {
                offline -> respond("", HttpStatusCode.ServiceUnavailable)
                request.url.encodedPath == "/teams/mine" ->
                    respond(json.encodeToString(ListSerializer(TeamSummary.serializer()), mine), HttpStatusCode.OK, jsonHeaders)
                else -> respond("[]", HttpStatusCode.OK, jsonHeaders)
            }
        }) { install(ContentNegotiation) { json(json) } }
        val config = ApiConfig("http://test")
        return TeamsViewModel(TeamRepository(DesiCricsApi(http, { null }, config), config, Analytics.None), cache, uid)
            .also { store.put("vm${store.keys().size}", it) }
    }

    private suspend fun TeamsViewModel.awaitState(check: (TeamsUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5_000) { state.first(check) } }

    @Test
    fun theUsersTeamsFromLastTimeShowOffline() = runTest {
        viewModel().apply { refresh() }.awaitState { !it.loading && !it.browsing }

        // The app starts again with no connection.
        offline = true
        val vm = viewModel()
        vm.refresh()
        val shown = vm.awaitState { !it.loading && !it.browsing }
        assertEquals(mine, shown.teams)
        assertTrue(shown.stale)
        assertFalse(shown.loadFailed)
        assertTrue(shown.browseFailed)

        // Back online, they're fresh again.
        offline = false
        vm.refresh()
        val fresh = vm.awaitState { !it.stale && !it.browsing }
        assertEquals(mine, fresh.teams)
        assertFalse(fresh.browseFailed)
    }

    @Test
    fun anotherUsersTeamsAreNeverShown() = runTest {
        viewModel(uid = "someone else").apply { refresh() }.awaitState { !it.loading && !it.browsing }
        offline = true
        val vm = viewModel()
        vm.refresh()
        val shown = vm.awaitState { !it.loading && !it.browsing }
        assertTrue(shown.teams.isEmpty())
        assertTrue(shown.loadFailed)
        assertFalse(shown.stale)
    }
}
