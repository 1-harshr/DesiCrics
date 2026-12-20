package com.harsh.desicrics

import com.harsh.desicrics.data.SocialRepository
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.SearchResults
import com.harsh.desicrics.ui.social.SearchUiState
import com.harsh.desicrics.ui.social.SearchViewModel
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
import kotlinx.serialization.json.Json
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A search that can't reach the server says so instead of "Nothing matches that" (#139). */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val json = Json { ignoreUnknownKeys = true }
    private var offline = true
    private val rohan = PlayerSummary("p1", "Rohan Iyer")

    private fun viewModel(): SearchViewModel {
        val http = HttpClient(MockEngine {
            if (offline) throw java.io.IOException("No network")
            respond(
                json.encodeToString(SearchResults.serializer(), SearchResults(players = listOf(rohan))),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }) { install(ContentNegotiation) { json(json) } }
        val config = ApiConfig("http://test")
        return SearchViewModel(SocialRepository(DesiCricsApi(http, { null }, config), config))
    }

    private suspend fun SearchViewModel.awaitState(check: (SearchUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5_000) { state.first(check) } }

    @Test
    fun anOfflineSearchFailsAndRetryFindsThePlayer() = runTest {
        val vm = viewModel()
        vm.search("Rohan")
        vm.awaitState { it.failed && !it.searching }

        offline = false
        vm.retry()
        val found = vm.awaitState { !it.searching && !it.failed && it.results.players.isNotEmpty() }
        assertEquals(listOf(rohan), found.results.players)
    }

    @Test
    fun clearingTheQueryClearsTheError() = runTest {
        val vm = viewModel()
        vm.search("Rohan")
        vm.awaitState { it.failed }
        vm.search("R")
        assertFalse(vm.state.value.failed)
        assertTrue(vm.state.value.results.players.isEmpty())
    }
}
