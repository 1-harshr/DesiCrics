package com.harsh.desicrics

import androidx.lifecycle.viewModelScope
import com.harsh.desicrics.api.AddMemberRequest
import com.harsh.desicrics.api.ApiError
import com.harsh.desicrics.data.Analytics
import com.harsh.desicrics.data.SocialRepository
import com.harsh.desicrics.data.TeamRepository
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.SavedTeam
import com.harsh.desicrics.model.TeamMember
import com.harsh.desicrics.model.TeamRole
import com.harsh.desicrics.ui.teams.TeamUiState
import com.harsh.desicrics.ui.teams.TeamViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The team page against a fake server that keeps its roster. */
@OptIn(ExperimentalCoroutinesApi::class)
class TeamViewModelTest {

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    private val created = mutableListOf<TeamViewModel>()

    @AfterTest
    fun tearDown() {
        runBlocking { created.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        Dispatchers.resetMain()
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun member(id: String, name: String, role: TeamRole = TeamRole.MEMBER, placeholder: Boolean = false) =
        TeamMember(PlayerSummary(id, name, isPlaceholder = placeholder), role)

    /** Asha runs the team; adds of a number already in it are refused, as the server does. */
    private fun viewModel(
        members: List<TeamMember> = listOf(member("asha", "Asha", TeamRole.ADMIN)),
        adds: MutableList<AddMemberRequest> = CopyOnWriteArrayList(),
        /** The team as the server has it, changed by the test to stand for someone else's doing; null when it's gone. */
        server: AtomicReference<SavedTeam?> = AtomicReference(SavedTeam("t1", "Strikers", "Pune", "asha", members)),
    ): TeamViewModel {
        var team = server.get() ?: SavedTeam("t1", "Strikers", "Pune", "asha", members)
        val http = HttpClient(MockEngine { request ->
            val path = request.url.encodedPath
            when {
                request.method == HttpMethod.Post && path == "/teams/t1/members" -> {
                    val body = json.decodeFromString(AddMemberRequest.serializer(), (request.body as TextContent).text)
                    adds += body
                    // Another admin added a Zed the app hasn't loaded yet.
                    val staleName = body.placeholderName == "Zed" && body.placeholderPhone == null && !body.sameNameOk
                    if (staleName) {
                        respond(json.encodeToString(ApiError.serializer(), ApiError("There's already a player with that name in the team")), HttpStatusCode.Conflict, jsonHeaders)
                    } else if (body.placeholderPhone == "+919000000000") {
                        respond(json.encodeToString(ApiError.serializer(), ApiError("They're already in the team")), HttpStatusCode.Conflict, jsonHeaders)
                    } else {
                        team = team.copy(members = team.members + member("p${team.members.size}", body.placeholderName!!, placeholder = true))
                        server.set(team)
                        respond(json.encodeToString(SavedTeam.serializer(), team), HttpStatusCode.OK, jsonHeaders)
                    }
                }
                path == "/teams/t1" -> server.get()?.let { latest ->
                    team = latest
                    respond(json.encodeToString(SavedTeam.serializer(), latest), HttpStatusCode.OK, jsonHeaders)
                } ?: respond(json.encodeToString(ApiError.serializer(), ApiError("Team not found")), HttpStatusCode.NotFound, jsonHeaders)
                else -> respond("[]", HttpStatusCode.OK, jsonHeaders)
            }
        }) { install(ContentNegotiation) { json(json) } }
        val config = ApiConfig("http://test")
        val api = DesiCricsApi(http, { null }, config)
        return TeamViewModel("t1", TeamRepository(api, config, Analytics.None), SocialRepository(api, config), "asha").also { created += it }
    }

    private suspend fun TeamViewModel.awaitState(check: (TeamUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5_000) { state.first(check) } }

    @Test
    fun aRefusedNewPlayerKeepsWhatWasTyped() = runTest {
        val vm = viewModel()
        vm.awaitState { it.team != null && it.following != null }

        vm.addPlaceholder("Kedar", "+919000000000")
        val refused = vm.awaitState { !it.addingPlaceholder && it.actionFailed }
        // The sheet clears its fields only when this goes up.
        assertEquals(0, refused.placeholdersAdded)
        assertEquals("They're already in the team", refused.actionError)

        vm.addPlaceholder("Kedar", "+919876543210")
        val added = vm.awaitState { !it.addingPlaceholder && it.placeholdersAdded == 1 }
        assertEquals(false, added.actionFailed)
        assertTrue(added.team!!.members.any { it.player.name == "Kedar" })
    }

    @Test
    fun aSecondPlayerOfTheSameNameIsAskedAboutFirst() = runTest {
        val adds = CopyOnWriteArrayList<AddMemberRequest>()
        val vm = viewModel(listOf(member("asha", "Asha", TeamRole.ADMIN), member("p1", "Rahul", placeholder = true)), adds)
        vm.awaitState { it.team != null && it.following != null }

        // Without a number, the name already in the team is held back for the admin to confirm.
        vm.addPlaceholder(" rahul ", "")
        assertEquals("rahul", vm.state.value.sameName)
        assertTrue(adds.isEmpty())

        // With a number they can be told apart, so it goes straight in.
        vm.addPlaceholder("Rahul", "+919876543210")
        vm.awaitState { !it.addingPlaceholder && it.placeholdersAdded == 1 }

        // Confirmed: a second Rahul.
        vm.addPlaceholder("Rahul", "", sameNameOk = true)
        val added = vm.awaitState { !it.addingPlaceholder && it.placeholdersAdded == 2 }
        assertEquals(listOf(false, true), adds.map { it.sameNameOk })
        assertEquals(null, added.sameName)
        assertEquals(3, added.team!!.members.count { it.player.name == "Rahul" })
    }

    @Test
    fun aSameNameTheServerKnowsAboutIsAskedAboutToo() = runTest {
        val adds = CopyOnWriteArrayList<AddMemberRequest>()
        val vm = viewModel(adds = adds)
        vm.awaitState { it.team != null && it.following != null }

        // The roster the app has doesn't show a Zed, but the server's does: ask rather than refuse.
        vm.addPlaceholder("Zed", "")
        val asked = vm.awaitState { !it.addingPlaceholder && it.sameName != null }
        assertEquals("Zed", asked.sameName)
        assertEquals(false, asked.actionFailed)

        vm.addPlaceholder("Zed", "", sameNameOk = true)
        vm.awaitState { !it.addingPlaceholder && it.placeholdersAdded == 1 }
        assertEquals(listOf(false, true), adds.map { it.sameNameOk })

        // Closing the sheet forgets the question.
        vm.addPlaceholder("Zed", "")
        assertEquals("Zed", vm.state.value.sameName)
        vm.clearError()
        assertEquals(null, vm.state.value.sameName)
    }

    @Test
    fun someoneWhoJoinedWithTheCodeShowsUpOnRefresh() = runTest {
        val asha = member("asha", "Asha", TeamRole.ADMIN)
        val server = AtomicReference<SavedTeam?>(SavedTeam("t1", "Strikers", "Pune", "asha", listOf(asha)))
        val vm = viewModel(server = server)
        vm.awaitState { it.team != null && it.following != null }

        // Dev joins with the code while the admin has the invite on show.
        server.set(server.get()!!.copy(members = listOf(asha, member("dev", "Dev"))))
        vm.refresh(pulled = true)
        val refreshed = vm.awaitState { !it.refreshing && it.team!!.members.size == 2 }
        assertEquals(listOf("asha", "dev"), refreshed.team!!.members.map { it.player.profileId })
        assertEquals(false, refreshed.loadFailed)
    }

    @Test
    fun aDeletedTeamSaysSoRatherThanBlamingTheConnection() = runTest {
        val vm = viewModel(server = AtomicReference(null))
        val missing = vm.awaitState { !it.loading }
        assertTrue(missing.notFound)
        assertEquals(null, missing.team)
        // Nothing to load again: coming back to the page doesn't keep asking.
        vm.refresh()
        assertEquals(false, vm.state.value.loading)
    }
}
