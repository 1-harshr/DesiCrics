package com.harsh.desicrics

import com.harsh.desicrics.data.Analytics
import com.harsh.desicrics.data.AuctionRepository
import com.harsh.desicrics.data.TeamRepository
import com.harsh.desicrics.data.TournamentRepository
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.model.Tournament
import com.harsh.desicrics.model.TournamentDetails
import com.harsh.desicrics.model.TournamentFormat
import com.harsh.desicrics.ui.tournament.TournamentUiState
import com.harsh.desicrics.ui.tournament.TournamentViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The confirm sheets (#100, #101) close once their action goes through, and stay up with the error when it doesn't. */
@OptIn(ExperimentalCoroutinesApi::class)
class TournamentConfirmTest {

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    private val tournament = Tournament("x", "QA Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 10, createdBy = "me")

    /** A server where starting succeeds when [startWorks], and anything else that changes the tournament fails. */
    private fun viewModel(startWorks: Boolean): TournamentViewModel {
        val http = HttpClient(MockEngine { request ->
            val path = request.url.encodedPath
            when {
                path == "/tournaments/x" && request.method == HttpMethod.Get ->
                    respond(json.encodeToString(TournamentDetails.serializer(), TournamentDetails(tournament)), HttpStatusCode.OK, jsonHeaders)
                path == "/tournaments/x/start" && startWorks ->
                    respond(json.encodeToString(TournamentDetails.serializer(), TournamentDetails(tournament.copy(started = true))), HttpStatusCode.OK, jsonHeaders)
                path == "/teams/mine" -> respond("[]", HttpStatusCode.OK, jsonHeaders)
                else -> respond("", HttpStatusCode.InternalServerError)
            }
        }) { install(ContentNegotiation) { json(json) } }
        val config = ApiConfig("http://test")
        val api = DesiCricsApi(http, { null }, config)
        return TournamentViewModel("x", TournamentRepository(api, config, Analytics.None), TeamRepository(api, config, Analytics.None), AuctionRepository(api), "me")
    }

    private suspend fun TournamentViewModel.awaitState(check: (TournamentUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5_000) { state.first(check) } }

    @Test
    fun startClosesTheSheetOnceTheTournamentHasStarted() = runTest {
        val vm = viewModel(startWorks = true)
        vm.awaitState { it.details != null }
        val closed = java.util.concurrent.atomic.AtomicInteger()
        vm.start(onDone = { closed.incrementAndGet() })
        vm.awaitState { it.details?.tournament?.started == true && !it.saving }
        // onDone runs just after that state is set, on the request's thread.
        withContext(Dispatchers.Default) { withTimeout(5_000) { while (closed.get() == 0) delay(10) } }
        assertEquals(1, closed.get())
    }

    @Test
    fun aFailedRemoveKeepsTheSheetUpWithTheError() = runTest {
        val vm = viewModel(startWorks = false)
        vm.awaitState { it.details != null }
        var closed = 0
        vm.removePlayer("p1", onDone = { closed++ })
        val state = vm.awaitState { !it.saving && it.actionFailed }
        assertTrue(state.actionFailed)
        assertEquals(0, closed)
    }
}
