package com.harsh.desicrics

import androidx.lifecycle.ViewModelStore
import com.harsh.desicrics.data.CommunityRepository
import com.harsh.desicrics.data.SocialRepository
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.model.Follow
import com.harsh.desicrics.model.FollowType
import com.harsh.desicrics.model.PlayerRanking
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.TeamRanking
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.ui.onboarding.Suggestion
import com.harsh.desicrics.model.SearchResults
import com.harsh.desicrics.ui.social.SearchUiState
import com.harsh.desicrics.ui.social.SearchViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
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
import java.util.concurrent.ConcurrentLinkedQueue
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

    /** Every view model a test makes, cleared before Main is reset so none of their work runs into the next test. */
    private val store = ViewModelStore()

    @AfterTest
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private val json = Json { ignoreUnknownKeys = true }
    @Volatile private var offline = true
    private val rohan = PlayerSummary("p1", "Rohan Iyer")

    /** Follow and unfollow calls, as "PUT /follows/team/t1"; the mock engine may call from another thread. */
    private val followCalls = ConcurrentLinkedQueue<String>()
    @Volatile private var followFails = false
    private val followed = CompletableDeferred<Unit>()

    private fun MockRequestHandleScope.ok(body: String) =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))

    private fun viewModel(city: String = "", myId: String? = "me"): SearchViewModel {
        val http = HttpClient(MockEngine { request ->
            if (offline) throw java.io.IOException("No network")
            val path = request.url.encodedPath
            when {
                path == "/rankings/teams" -> ok(
                    json.encodeToString(
                        ListSerializer(TeamRanking.serializer()),
                        listOf(TeamRanking(TeamSummary("t1", "Wakad Warriors", "Pune", 11), rating = 1200, played = 4)),
                    ),
                )
                path == "/rankings/players" -> ok(
                    json.encodeToString(
                        ListSerializer(PlayerRanking.serializer()),
                        listOf(PlayerRanking(PlayerSummary("me", "Me"), 90, 4), PlayerRanking(rohan, 80, 4)),
                    ),
                )
                path == "/follows" && request.method == HttpMethod.Get ->
                    ok(json.encodeToString(ListSerializer(Follow.serializer()), listOf(Follow(FollowType.PLAYER, "p1", "Rohan Iyer"))))
                path.startsWith("/follows/") -> {
                    followCalls += "${request.method.value} $path"
                    followed.complete(Unit)
                    if (followFails) respond("", HttpStatusCode.InternalServerError) else respond("", HttpStatusCode.NoContent)
                }
                else -> ok(json.encodeToString(SearchResults.serializer(), SearchResults(players = listOf(rohan))))
            }
        }) { install(ContentNegotiation) { json(json) } }
        val config = ApiConfig("http://test")
        val api = DesiCricsApi(http, { null }, config)
        return SearchViewModel(SocialRepository(api, config), CommunityRepository(api), city, myId)
            .also { store.put("vm${store.keys().size}", it) }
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

    @Test
    fun beforeTypingItSuggestsTheTopTeamsAndPlayersInTheCity() = runTest {
        // The empty inbox's "Find teams and players to follow" lands here, so it needs something to follow (#253).
        offline = false
        val vm = viewModel(city = "Pune")
        val loaded = vm.awaitState { it.suggestions != null }
        assertEquals(
            listOf(
                Suggestion(FollowType.TEAM, "t1", "Wakad Warriors", "Pune", null),
                // Not the player themselves; Rohan is already followed.
                Suggestion(FollowType.PLAYER, "p1", "Rohan Iyer", "", null, following = true),
            ),
            loaded.suggestions,
        )

        val team = loaded.suggestions!!.first()
        vm.toggleFollow(team)
        assertTrue(vm.state.value.suggestions!!.first().following)
        withContext(Dispatchers.Default) { withTimeout(5_000) { followed.await() } }
        assertEquals(listOf("PUT /follows/team/t1"), followCalls.toList())
        assertTrue(vm.state.value.suggestions!!.first().following)
    }

    @Test
    fun aFollowThatFailsIsTakenBack() = runTest {
        offline = false
        followFails = true
        val vm = viewModel(city = "Pune")
        val team = vm.awaitState { it.suggestions != null }.suggestions!!.first()
        vm.toggleFollow(team)
        vm.awaitState { followCalls.isNotEmpty() && it.suggestions?.first()?.following == false }
    }

    @Test
    fun noCityOrNoConnectionSuggestsNothing() = runTest {
        assertEquals(emptyList(), viewModel(city = " ").state.value.suggestions)
        assertEquals(emptyList(), viewModel(city = "Pune").awaitState { it.suggestions != null }.suggestions)
    }
}
