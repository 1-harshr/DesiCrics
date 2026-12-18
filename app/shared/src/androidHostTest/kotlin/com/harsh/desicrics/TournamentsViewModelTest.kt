package com.harsh.desicrics

import com.harsh.desicrics.api.CreateTournamentRequest
import com.harsh.desicrics.data.Analytics
import com.harsh.desicrics.data.TournamentRepository
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.model.Tournament
import com.harsh.desicrics.model.TournamentDetails
import com.harsh.desicrics.model.TournamentFormat
import com.harsh.desicrics.model.TournamentSummary
import com.harsh.desicrics.ui.tournament.TournamentsUiState
import com.harsh.desicrics.ui.tournament.TournamentsViewModel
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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Tournaments tab against a fake server that keeps the tournaments it is asked to create. */
@OptIn(ExperimentalCoroutinesApi::class)
class TournamentsViewModelTest {

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    /** The city of each open-tournaments request, in order. */
    private val openCities = java.util.concurrent.CopyOnWriteArrayList<String>()

    private fun viewModel(city: String = ""): TournamentsViewModel {
        val mine = mutableListOf<TournamentSummary>()
        val http = HttpClient(MockEngine { request ->
            val path = request.url.encodedPath
            when {
                request.method == HttpMethod.Post && path == "/tournaments" -> {
                    val t = Tournament("t${mine.size + 1}", "QA Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 10, createdBy = "me")
                    mine += TournamentSummary(t.id, t.name, "", t.format, 0, isOrganiser = true)
                    respond(json.encodeToString(TournamentDetails.serializer(), TournamentDetails(t)), HttpStatusCode.OK, jsonHeaders)
                }
                path == "/tournaments/open" -> {
                    openCities += request.url.parameters["city"].orEmpty()
                    respond("[]", HttpStatusCode.OK, jsonHeaders)
                }
                path == "/tournaments/mine" ->
                    respond(json.encodeToString(ListSerializer(TournamentSummary.serializer()), mine.toList()), HttpStatusCode.OK, jsonHeaders)
                else -> respond("[]", HttpStatusCode.OK, jsonHeaders)
            }
        }) { install(ContentNegotiation) { json(json) } }
        val config = ApiConfig("http://test")
        return TournamentsViewModel(city, TournamentRepository(DesiCricsApi(http, { null }, config), config, Analytics.None))
    }

    private suspend fun TournamentsViewModel.awaitState(check: (TournamentsUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5_000) { state.first(check) } }

    @Test
    fun aNewTournamentIsInTheListWithoutReopeningTheApp() = runTest {
        val vm = viewModel()
        vm.awaitState { !it.loading }
        assertEquals(emptyList(), vm.state.value.tournaments)
        vm.create(CreateTournamentRequest(name = "QA Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 10))
        val state = vm.awaitState { it.tournaments.isNotEmpty() }
        // Which tournament to open waits in the state for the screen, so a rotation can't lose it.
        assertEquals("t1", state.created)
        assertEquals(listOf("QA Cup"), state.tournaments.map { it.name })
        vm.createdOpened()
        assertEquals(null, vm.state.value.created)
    }

    @Test
    fun aPullShowsTheSpinnerUntilTheListIsBack() = runTest {
        val vm = viewModel()
        vm.awaitState { !it.loading }
        vm.refresh(pulled = true)
        vm.awaitState { !it.refreshing }
    }

    @Test
    fun openTournamentsFollowANewProfileCity() = runTest {
        val vm = viewModel(city = "Pune")
        vm.awaitState { !it.loading }
        vm.followProfileCity("Mumbai")
        assertEquals("Mumbai", vm.state.value.city)
        withContext(Dispatchers.Default) { withTimeout(5_000) { while (openCities.lastOrNull() != "Mumbai") kotlinx.coroutines.delay(10) } }
    }

    @Test
    fun aCityTheUserTypedStaysWhenTheProfileCityChanges() = runTest {
        val vm = viewModel(city = "Pune")
        vm.awaitState { !it.loading }
        vm.setCity("Nashik")
        vm.followProfileCity("Mumbai")
        assertEquals("Nashik", vm.state.value.city)
    }
}
