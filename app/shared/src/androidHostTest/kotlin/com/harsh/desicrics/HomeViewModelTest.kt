package com.harsh.desicrics

import com.harsh.desicrics.data.Analytics
import com.harsh.desicrics.data.MatchRepository
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchStatus
import com.harsh.desicrics.model.Team
import com.harsh.desicrics.model.TodayFeed
import com.harsh.desicrics.model.TossDecision
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.ui.home.HomeUiState
import com.harsh.desicrics.ui.home.HomeViewModel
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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

/** Home keeps the feed it has when the user comes back to it (#94). */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    private val live = Match(
        id = "m1", createdBy = "me", createdAt = 0, teamA = Team("Reds", emptyList()), teamB = Team("Blues", emptyList()),
        oversPerInnings = 10, tossWinner = TeamSide.A, tossDecision = TossDecision.BAT, status = MatchStatus.IN_PROGRESS,
    )

    /** Online until [offline] is set; then every feed request fails. */
    private var offline = false

    private fun viewModel(): HomeViewModel {
        val http = HttpClient(MockEngine {
            if (offline) respond("", HttpStatusCode.ServiceUnavailable)
            else respond(json.encodeToString(TodayFeed.serializer(), TodayFeed(live = listOf(live), unreadNotifications = 2)), HttpStatusCode.OK, jsonHeaders)
        }) { install(ContentNegotiation) { json(json) } }
        val config = ApiConfig("http://test")
        return HomeViewModel(MatchRepository(DesiCricsApi(http, { null }, config), Analytics.None), currentUid = "me")
    }

    private suspend fun HomeViewModel.awaitState(check: (HomeUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5_000) { state.first(check) } }

    @Test
    fun comingBackOfflineKeepsTheLastFeedOnScreen() = runTest {
        val vm = viewModel()
        val watching = backgroundScope.launch { vm.state.collect {} }
        vm.awaitState { !it.loading }
        assertEquals(listOf(live), vm.state.value.feed.live)

        // Away from Home for longer than the 5 s the feed keeps polling without anyone watching.
        watching.cancel()
        advanceTimeBy(6_000)
        offline = true

        val seen = mutableListOf<HomeUiState>()
        backgroundScope.launch { vm.state.collect { seen += it } }
        vm.awaitState { it.loadFailed }
        assertTrue(seen.none { it.feed.live.isEmpty() }, "The feed emptied while it refreshed: $seen")
        assertFalse(vm.state.value.loading)
        assertEquals(2, vm.state.value.feed.unreadNotifications)
    }
}
