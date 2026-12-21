package com.harsh.desicrics

import androidx.lifecycle.viewModelScope
import com.harsh.desicrics.api.ApiError
import com.harsh.desicrics.api.DirectoryRequest
import com.harsh.desicrics.data.Analytics
import com.harsh.desicrics.data.CommunityRepository
import com.harsh.desicrics.data.TeamRepository
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.model.DirectoryEntry
import com.harsh.desicrics.model.DirectoryKind
import com.harsh.desicrics.ui.community.CommunityTab
import com.harsh.desicrics.ui.community.CommunityUiState
import com.harsh.desicrics.ui.community.CommunityViewModel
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
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The community screen's directory against a fake server that keeps what's added. */
@OptIn(ExperimentalCoroutinesApi::class)
class CommunityViewModelTest {

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    private val created = mutableListOf<CommunityViewModel>()

    @AfterTest
    fun tearDown() {
        runBlocking { created.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        Dispatchers.resetMain()
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    private val entries = mutableListOf<DirectoryEntry>()

    private fun viewModel(): CommunityViewModel {
        val http = HttpClient(MockEngine { request ->
            val path = request.url.encodedPath
            when {
                // Asha's post was answered already, from another phone.
                request.method == HttpMethod.Post && path == "/looking-for/p1/responses" ->
                    respond(json.encodeToString(ApiError.serializer(), ApiError("You've already answered this one")), HttpStatusCode.Conflict, jsonHeaders)
                request.method == HttpMethod.Post && path == "/directory" -> {
                    val body = json.decodeFromString(DirectoryRequest.serializer(), (request.body as TextContent).text)
                    val entry = DirectoryEntry("e${entries.size + 1}", body.kind, body.name, body.city, body.phone, body.notes, "me")
                    synchronized(entries) { entries += entry }
                    respond(json.encodeToString(DirectoryEntry.serializer(), entry), HttpStatusCode.Created, jsonHeaders)
                }
                path == "/directory" -> {
                    val kind = request.url.parameters["kind"]
                    val list = synchronized(entries) { entries.filter { it.kind.name == kind } }
                    respond(json.encodeToString(ListSerializer(DirectoryEntry.serializer()), list), HttpStatusCode.OK, jsonHeaders)
                }
                else -> respond("[]", HttpStatusCode.OK, jsonHeaders)
            }
        }) { install(ContentNegotiation) { json(json) } }
        val config = ApiConfig("http://test")
        val api = DesiCricsApi(http, { null }, config)
        return CommunityViewModel("Pune", CommunityRepository(api), TeamRepository(api, config, Analytics.None)).also { created += it }
    }

    private suspend fun CommunityViewModel.awaitState(check: (CommunityUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5_000) { state.first(check) } }

    @Test
    fun anUmpireAddedFromTheGroundsTabIsFiledAsAnUmpire() = runTest {
        val vm = viewModel()
        vm.setTab(CommunityTab.DIRECTORY)
        vm.awaitState { !it.loading }
        assertEquals(DirectoryKind.GROUND, vm.state.value.directoryKind)

        var done = false
        vm.addEntry(DirectoryKind.UMPIRE, " Ramesh ", "+919876543210", "Weekends", onDone = { done = true })
        val state = vm.awaitState { !it.saving && it.directory.isNotEmpty() }

        assertEquals(true, done)
        assertEquals(DirectoryKind.UMPIRE, entries.single().kind)
        assertEquals("Ramesh", entries.single().name)
        // The list switches to umpires, where the new entry is.
        assertEquals(DirectoryKind.UMPIRE, state.directoryKind)
        assertEquals(listOf("Ramesh"), state.directory.map { it.name })
    }

    @Test
    fun aSecondReplyToTheSamePostSaysSoRatherThanBlamingTheConnection() = runTest {
        val vm = viewModel()
        vm.awaitState { !it.loading }

        var done = false
        vm.respond("p1", "Still keen", "+919876543210", onDone = { done = true })
        val state = vm.awaitState { !it.saving }

        assertTrue(state.alreadyAnswered)
        assertFalse(state.actionFailed)
        assertTrue("p1" in state.answered)
        // The sheet stays open to say why.
        assertFalse(done)
        vm.clearError()
        assertFalse(vm.state.value.alreadyAnswered)
    }
}
