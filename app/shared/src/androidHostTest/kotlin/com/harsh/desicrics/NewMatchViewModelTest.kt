package com.harsh.desicrics

import com.harsh.desicrics.api.CreateMatchRequest
import com.harsh.desicrics.api.MatchDetails
import com.harsh.desicrics.api.MatchSetupError
import com.harsh.desicrics.data.Analytics
import com.harsh.desicrics.data.MatchRepository
import com.harsh.desicrics.data.TeamRepository
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.SavedTeam
import com.harsh.desicrics.model.Team
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.model.TossDecision
import com.harsh.desicrics.ui.newmatch.NewMatchError
import com.harsh.desicrics.ui.newmatch.NewMatchFormState
import com.harsh.desicrics.ui.newmatch.NewMatchViewModel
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
import io.ktor.http.content.OutgoingContent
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The new match form against a fake server: each test answers the requests it cares about. */
@OptIn(ExperimentalCoroutinesApi::class)
class NewMatchViewModelTest {

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val strikers = SavedTeam("t1", "Andheri Strikers", "Mumbai", "me", emptyList())

    private fun viewModel(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): NewMatchViewModel {
        val http = HttpClient(MockEngine(handler)) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }
        val config = ApiConfig("http://test")
        val api = DesiCricsApi(http, { null }, config)
        return NewMatchViewModel(MatchRepository(api, Analytics.None), TeamRepository(api, config, Analytics.None))
    }

    private fun MockRequestHandleScope.json(body: String) =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))

    /** The fake server answers off the test dispatcher, so this waits in real time. */
    private suspend fun NewMatchViewModel.awaitState(check: (NewMatchFormState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5_000) { state.first(check) } }

    @Test
    fun changeSquadOpensThatTeamsSquad() = runTest {
        val vm = viewModel { request ->
            assertEquals("/teams/t1", request.url.encodedPath)
            json(Json.encodeToString(SavedTeam.serializer(), strikers))
        }
        vm.update { it.copy(teamA = it.teamA.copy(name = strikers.name, teamId = strikers.id)) }
        vm.changeSquad(TeamSide.A)
        val state = vm.awaitState { it.squadTeam != null }
        assertEquals(strikers.id, state.squadTeam?.id)
        assertEquals(TeamSide.A, state.squadSide)
    }

    @Test
    fun aFailedTeamsLoadIsShownAndRetried() = runTest {
        var calls = 0
        val vm = viewModel {
            if (calls++ == 0) respond("", HttpStatusCode.InternalServerError)
            else json(Json.encodeToString(ListSerializer(TeamSummary.serializer()), listOf(TeamSummary("t1", "Andheri Strikers", "Mumbai", 11))))
        }
        vm.loadMyTeams()
        assertNull(vm.awaitState { it.myTeamsFailed }.myTeams)
        vm.loadMyTeams()
        val state = vm.awaitState { it.myTeams != null }
        assertFalse(state.myTeamsFailed)
        assertEquals(listOf("t1"), state.myTeams?.map { it.id })
    }

    @Test
    fun failuresSayWhatFailed() = runTest {
        val vm = viewModel { respond("", HttpStatusCode.InternalServerError) }
        vm.pickTeam(TeamSide.B, "t1")
        assertEquals(NewMatchError.LoadTeamFailed, vm.awaitState { it.error != null }.error)
        vm.setTeamName(TeamSide.A, "Andheri Strikers")
        vm.saveTeam(TeamSide.A)
        assertEquals(NewMatchError.SaveTeamFailed, vm.awaitState { it.error != null && !it.saving }.error)
    }

    @Test
    fun aSavedTeamKeepsItsInviteToShare() = runTest {
        val vm = viewModel { json(Json.encodeToString(SavedTeam.serializer(), strikers.copy(joinCode = "AB3XY9"))) }
        vm.setTeamName(TeamSide.A, strikers.name)
        vm.saveTeam(TeamSide.A)
        val saved = vm.awaitState { it.teamA.teamId != null }.teamA
        assertEquals("AB3XY9", saved.joinCode)
        assertEquals("http://test/join/AB3XY9", saved.inviteLink)
        vm.clearTeam(TeamSide.A)
        assertNull(vm.state.value.teamA.joinCode)
    }

    /** Fills in a valid two-a-side match and creates it, returning the request the server got. */
    private suspend fun createdRequest(startNow: Boolean): CreateMatchRequest = createdMatch(startNow).first

    /** Like [createdRequest], also returning the form and how many requests the server got. */
    private suspend fun createdMatch(startNow: Boolean): Triple<CreateMatchRequest, NewMatchViewModel, () -> Int> {
        var sent: CreateMatchRequest? = null
        var calls = 0
        val vm = viewModel { request ->
            calls++
            assertEquals("/matches", request.url.encodedPath)
            val body = (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
            sent = Json.decodeFromString(CreateMatchRequest.serializer(), body)
            val match = Match("m1", "me", 0L, Team("Reds", emptyList()), Team("Blues", emptyList()), 5, TeamSide.B, TossDecision.BOWL)
            json(Json.encodeToString(MatchDetails.serializer(), MatchDetails(match, emptyList())))
        }
        vm.setTeamName(TeamSide.A, "Reds")
        listOf("R1", "R2").forEach { vm.addPlayer(TeamSide.A, it) }
        vm.setTeamName(TeamSide.B, "Blues")
        listOf("B1", "B2").forEach { vm.addPlayer(TeamSide.B, it) }
        vm.update { it.copy(tossWinner = TeamSide.B, tossDecision = TossDecision.BOWL) }
        vm.create(startNow)
        val state = vm.awaitState { !it.saving && it.created != null }
        assertEquals("m1", state.created)
        return Triple(checkNotNull(sent), vm, { calls })
    }

    @Test
    fun aCreatedMatchWaitsForTheScreenAndIsntCreatedTwice() = runTest {
        val (_, vm, calls) = createdMatch(startNow = false)
        // A second tap, say after the screen was recreated, doesn't make another match.
        vm.create()
        assertEquals(1, calls())
        assertEquals("m1", vm.state.value.created)
        vm.createdOpened()
        assertNull(vm.state.value.created)
    }

    @Test
    fun aMatchStartedNowGoesStraightToScoringWithItsToss() = runTest {
        val request = createdRequest(startNow = true)
        assertFalse(request.pending)
        assertEquals(TeamSide.B, request.tossWinner)
        assertEquals(TossDecision.BOWL, request.tossDecision)
    }

    @Test
    fun aMatchIsScheduledUntilPlayStartsByDefault() = runTest {
        assertTrue(createdRequest(startNow = false).pending)
    }

    @Test
    fun teamBCantTakeTeamAsName() = runTest {
        val vm = viewModel { error("no requests expected") }
        vm.setTeamName(TeamSide.A, "QA Lions")
        assertTrue(vm.canContinue(TeamSide.A))
        vm.setTeamName(TeamSide.B, "  qa lions ")
        assertFalse(vm.canContinue(TeamSide.B))
        assertEquals(NewMatchError.Invalid(MatchSetupError.SAME_TEAM_NAMES), vm.state.value.error)
        vm.setTeamName(TeamSide.B, "QA Tigers")
        assertNull(vm.state.value.error)
        assertTrue(vm.canContinue(TeamSide.B))
    }
}
