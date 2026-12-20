package com.harsh.desicrics

import com.harsh.desicrics.data.Analytics
import com.harsh.desicrics.data.AuctionRepository
import com.harsh.desicrics.data.TeamRepository
import com.harsh.desicrics.data.TournamentRepository
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.model.Tournament
import com.harsh.desicrics.model.TournamentDetails
import com.harsh.desicrics.model.TournamentFormat
import com.harsh.desicrics.ui.teams.TeamsUiState
import com.harsh.desicrics.ui.teams.TeamsViewModel
import com.harsh.desicrics.ui.tournament.TournamentUiState
import com.harsh.desicrics.ui.tournament.TournamentViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Retry on a screen that failed to load shows it is working, then the content (#162). */
@OptIn(ExperimentalCoroutinesApi::class)
class RetryFeedbackTest {

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    /** A server that is offline until [online] completes; requests made after that wait on it, then succeed. */
    private class FlakyServer {
        var offline = true
        val online = CompletableDeferred<Unit>()
    }

    private fun api(server: FlakyServer, answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): DesiCricsApi {
        val http = HttpClient(MockEngine { request ->
            if (server.offline) respond("", HttpStatusCode.ServiceUnavailable)
            else {
                server.online.await()
                answer(request)
            }
        }) { install(ContentNegotiation) { json(json) } }
        return DesiCricsApi(http, { null }, ApiConfig("http://test"))
    }

    private suspend fun <T> kotlinx.coroutines.flow.StateFlow<T>.await(check: (T) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(check) } }

    @Test
    fun tournamentRetryShowsTheSpinnerThenTheTournament() = runTest {
        val server = FlakyServer()
        val details = TournamentDetails(Tournament("x", "QA Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 10, createdBy = "u"))
        val api = api(server) { request ->
            when (request.url.encodedPath) {
                "/tournaments/x" -> respond(json.encodeToString(TournamentDetails.serializer(), details), HttpStatusCode.OK, jsonHeaders)
                else -> respond("", HttpStatusCode.NotFound)
            }
        }
        val config = ApiConfig("http://test")
        val vm = TournamentViewModel("x", TournamentRepository(api, config, Analytics.None), TeamRepository(api, config, Analytics.None), AuctionRepository(api), "me")
        vm.state.await<TournamentUiState> { it.loadFailed && !it.loading }

        server.offline = false
        vm.refresh()
        // Still on the error, with its button turned into a spinner.
        val retrying = vm.state.value
        assertTrue(retrying.loading && retrying.loadFailed)

        server.online.complete(Unit)
        val loaded = vm.state.await<TournamentUiState> { it.details != null }
        assertEquals(false, loaded.loading)
        assertEquals(false, loaded.loadFailed)
    }

    @Test
    fun teamsRetryShowsTheSpinnerThenTheTeams() = runTest {
        val server = FlakyServer()
        val api = api(server) { request ->
            when (request.url.encodedPath) {
                "/teams/mine" -> respond(json.encodeToString(ListSerializer(TeamSummary.serializer()), listOf(TeamSummary("t1", "Strikers", "", 3))), HttpStatusCode.OK, jsonHeaders)
                else -> respond("[]", HttpStatusCode.OK, jsonHeaders)
            }
        }
        val vm = TeamsViewModel(TeamRepository(api, ApiConfig("http://test"), Analytics.None))
        vm.refresh()
        vm.state.await<TeamsUiState> { it.loadFailed && !it.loading }

        server.offline = false
        vm.refresh()
        val retrying = vm.state.value
        assertTrue(retrying.loading && retrying.loadFailed)

        server.online.complete(Unit)
        val loaded = vm.state.await<TeamsUiState> { it.teams.isNotEmpty() }
        assertEquals(false, loaded.loading)
        assertEquals(false, loaded.loadFailed)
    }
}
