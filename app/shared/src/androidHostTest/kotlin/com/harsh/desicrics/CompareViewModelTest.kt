package com.harsh.desicrics

import com.harsh.desicrics.data.SocialRepository
import com.harsh.desicrics.data.StatsRepository
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.model.CareerStats
import com.harsh.desicrics.model.FormatFilter
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.ui.stats.CompareUiState
import com.harsh.desicrics.ui.stats.CompareViewModel
import com.harsh.desicrics.ui.stats.StatsFilter
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Compare against a fake server whose answers the test releases one at a time. */
@OptIn(ExperimentalCoroutinesApi::class)
class CompareViewModelTest {

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    private val bee = PlayerSummary("bee", "Bee")
    private val cee = PlayerSummary("cee", "Cee")

    /** Each request (player b, and season if set) waits on its own gate: true answers, false fails. */
    private val gates = mutableMapOf<String, CompletableDeferred<Boolean>>()

    private fun gate(key: String) = synchronized(gates) { gates.getOrPut(key) { CompletableDeferred() } }

    private fun viewModel(): CompareViewModel {
        val http = HttpClient(MockEngine { request ->
            val b = request.url.parameters["b"].orEmpty()
            val key = b + (request.url.parameters["season"]?.let { "@$it" } ?: "")
            if (!gate(key).await()) return@MockEngine respond("", HttpStatusCode.InternalServerError)
            val body = listOf(CareerStats("me", matches = 1), CareerStats(b, matches = if ("@" in key) 7 else 3))
            respond(json.encodeToString(ListSerializer(CareerStats.serializer()), body), HttpStatusCode.OK, jsonHeaders)
        }) { install(ContentNegotiation) { json(json) } }
        val config = ApiConfig("http://test")
        val api = DesiCricsApi(http, { null }, config)
        return CompareViewModel("me", StatsRepository(api), SocialRepository(api, config))
    }

    private suspend fun CompareViewModel.awaitState(check: (CompareUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5_000) { state.first(check) } }

    @Test
    fun pickingSomeoneElseClearsTheLastPlayersNumbers() = runTest {
        val vm = viewModel()
        vm.pick(bee)
        gate("bee").complete(true)
        vm.awaitState { it.stats != null }
        assertEquals("bee", vm.state.value.stats?.second?.profileId)

        vm.pick(cee)
        assertNull(vm.state.value.stats)
        assertTrue(vm.state.value.loading)

        // Cee's numbers never come: nothing of Bee's is left under Cee's name.
        gate("cee").complete(false)
        vm.awaitState { it.failed }
        assertNull(vm.state.value.stats)
        assertEquals(false, vm.state.value.loading)
    }

    @Test
    fun aSlowEarlierAnswerDoesNotReplaceTheLatestOne() = runTest {
        val vm = viewModel()
        vm.pick(bee)
        vm.pick(cee)
        gate("cee").complete(true)
        vm.awaitState { it.stats != null }
        // Bee's request was cancelled, so its late answer can't land.
        gate("bee").complete(true)
        assertEquals("cee", vm.state.value.stats?.second?.profileId)

        vm.setFilter(StatsFilter(season = 2026, format = FormatFilter.ALL))
        assertNull(vm.state.value.stats)
        gate("cee@2026").complete(true)
        vm.awaitState { it.stats != null }
        assertEquals(7, vm.state.value.stats?.second?.matches)
    }
}
