package com.harsh.desicrics.data.api

import com.harsh.desicrics.api.CitySuggestion
import com.harsh.desicrics.api.EndBeforeStartRequest

import com.harsh.desicrics.model.TeamInsights
import com.harsh.desicrics.api.AddAuctionPlayerRequest
import com.harsh.desicrics.api.AuctionPlayerRequest
import com.harsh.desicrics.api.BidRequest
import com.harsh.desicrics.api.CreateAuctionRequest
import com.harsh.desicrics.api.NextPlayerRequest
import com.harsh.desicrics.api.ReverseSaleRequest
import com.harsh.desicrics.model.AuctionDetails
import com.harsh.desicrics.model.AuctionSettings
import com.harsh.desicrics.api.AddMemberRequest
import com.harsh.desicrics.api.AddOrganiserRequest
import com.harsh.desicrics.api.AddTournamentPlayerRequest
import com.harsh.desicrics.api.CreateTournamentRequest
import com.harsh.desicrics.api.EntrySettingsRequest
import com.harsh.desicrics.api.PickupTeamsRequest
import com.harsh.desicrics.api.PlacePlayerRequest
import com.harsh.desicrics.api.SquadOfferRequest
import com.harsh.desicrics.api.DirectoryRequest
import com.harsh.desicrics.api.LookingForRequest
import com.harsh.desicrics.api.RespondRequest
import com.harsh.desicrics.api.CustomFixtureRequest
import com.harsh.desicrics.api.EnterTeamRequest
import com.harsh.desicrics.api.ReviewEntryRequest
import com.harsh.desicrics.api.ScheduleRequest
import com.harsh.desicrics.api.StartFixtureRequest
import com.harsh.desicrics.api.AddPlayerRequest
import com.harsh.desicrics.api.ClaimRequest
import com.harsh.desicrics.api.PushTokenRequest
import com.harsh.desicrics.api.SetRoleRequest
import com.harsh.desicrics.api.SupportRequest
import com.harsh.desicrics.api.TeamRequest
import com.harsh.desicrics.model.CareerStats
import com.harsh.desicrics.model.DirectoryEntry
import com.harsh.desicrics.model.DirectoryKind
import com.harsh.desicrics.model.Follow
import com.harsh.desicrics.model.LookingForKind
import com.harsh.desicrics.model.LookingForPost
import com.harsh.desicrics.model.PlayerRanking
import com.harsh.desicrics.model.TeamRanking
import com.harsh.desicrics.model.FormatFilter
import com.harsh.desicrics.model.LeaderboardMetric
import com.harsh.desicrics.model.LeaderboardRow
import com.harsh.desicrics.model.LeaderboardScope
import com.harsh.desicrics.model.FollowType
import com.harsh.desicrics.model.HeadToHead
import com.harsh.desicrics.model.Notification
import com.harsh.desicrics.model.PlayerPage
import com.harsh.desicrics.model.SearchResults
import com.harsh.desicrics.model.TodayFeed
import com.harsh.desicrics.model.TournamentDetails
import com.harsh.desicrics.model.TournamentSummary
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.SavedTeam
import com.harsh.desicrics.model.TeamRole
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.api.ApiError
import com.harsh.desicrics.api.CreateMatchRequest
import com.harsh.desicrics.api.HandoverCode
import com.harsh.desicrics.api.MatchDetails
import com.harsh.desicrics.api.UpdateProfileRequest
import com.harsh.desicrics.model.Delivery
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchEvent
import com.harsh.desicrics.model.UserProfile
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.websocket.receiveDeserialized
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Where the DesiCrics server is. Android emulators reach the host machine at 10.0.2.2. [publicUrl] is the
 * address people outside the app open (join links, public scorecards); it's the same server.
 */
data class ApiConfig(val baseUrl: String, val publicUrl: String = baseUrl)

/** Supplies the signed-in user's Firebase ID token; implemented by [com.harsh.desicrics.data.AuthRepository]. */
fun interface IdTokenProvider {
    suspend fun idToken(forceRefresh: Boolean): String?
}

class ApiException(val status: HttpStatusCode, message: String) : Exception(message)

/** Client for the Ktor server's REST API (see `core/.../api/Api.kt` for the routes). */
class DesiCricsApi(
    private val http: HttpClient,
    private val tokens: IdTokenProvider,
    config: ApiConfig,
) {
    private val baseUrl = config.baseUrl.trimEnd('/')

    /**
     * Pokes the server so one that sleeps when idle (Render's free plan takes about a minute to wake) is
     * up by the time the user has signed in. Failures don't matter: the real requests report their own.
     */
    suspend fun wakeUp() {
        runCatching { http.get(baseUrl) }
    }

    // Public pages, which need no account: what a link opened before signing in is for (#254).

    suspend fun teamForJoinCode(code: String): TeamSummary = call { get("$baseUrl/public/join/$code", it) }.body()

    suspend fun publicMatch(matchId: String): MatchDetails = call { get("$baseUrl/public/matches/$matchId", it) }.body()

    suspend fun publicTournament(id: String): TournamentDetails = call { get("$baseUrl/public/tournaments/$id", it) }.body()

    /** Null until the user finishes onboarding. */
    suspend fun myProfile(): UserProfile? = try {
        call { get("$baseUrl/me", it) }.body()
    } catch (e: ApiException) {
        if (e.status == HttpStatusCode.NotFound) null else throw e
    }

    suspend fun updateProfile(request: UpdateProfileRequest): UserProfile =
        call { put("$baseUrl/me") { it(); json(request) } }.body()

    suspend fun recentMatches(limit: Int): List<Match> =
        call { get("$baseUrl/matches") { it(); parameter("limit", limit) } }.body()

    suspend fun match(matchId: String): MatchDetails? = try {
        call { get("$baseUrl/matches/$matchId", it) }.body()
    } catch (e: ApiException) {
        if (e.status == HttpStatusCode.NotFound) null else throw e
    }

    suspend fun createMatch(request: CreateMatchRequest): MatchDetails =
        call { post("$baseUrl/matches") { it(); json(request) } }.body()

    suspend fun recordDelivery(matchId: String, delivery: Delivery): MatchDetails =
        call { post("$baseUrl/matches/$matchId/deliveries") { it(); json(delivery) } }.body()

    suspend fun recordEvent(matchId: String, event: MatchEvent): MatchDetails =
        call { post("$baseUrl/matches/$matchId/events") { it(); json(event) } }.body()

    suspend fun addPlayer(matchId: String, request: AddPlayerRequest): MatchDetails =
        call { post("$baseUrl/matches/$matchId/players") { it(); json(request) } }.body()

    suspend fun startHandover(matchId: String): HandoverCode =
        call { post("$baseUrl/matches/$matchId/handover", it) }.body()

    /** Null if the code is wrong or has expired. */
    suspend fun takeHandover(code: String): MatchDetails? = try {
        call { post("$baseUrl/handover/$code", it) }.body()
    } catch (e: ApiException) {
        if (e.status == HttpStatusCode.NotFound) null else throw e
    }

    // Teams, players and the account.

    suspend fun myTeams(): List<TeamSummary> = call { get("$baseUrl/teams/mine", it) }.body()

    suspend fun requestedTeams(): List<TeamSummary> = call { get("$baseUrl/teams/requested", it) }.body()

    /** Every team, or those matching [query] by name or code, a page at a time from [offset]. */
    suspend fun browseTeams(query: String, offset: Int): List<TeamSummary> =
        call { get("$baseUrl/teams") { it(); parameter("q", query); parameter("offset", offset) } }.body()

    suspend fun createTeam(request: TeamRequest): SavedTeam = call { post("$baseUrl/teams") { it(); json(request) } }.body()

    suspend fun team(teamId: String): SavedTeam = call { get("$baseUrl/teams/$teamId", it) }.body()

    suspend fun updateTeam(teamId: String, request: TeamRequest): SavedTeam =
        call { put("$baseUrl/teams/$teamId") { it(); json(request) } }.body()

    suspend fun addMember(teamId: String, request: AddMemberRequest): SavedTeam =
        call { post("$baseUrl/teams/$teamId/members") { it(); json(request) } }.body()

    suspend fun setRole(teamId: String, profileId: String, role: TeamRole): SavedTeam =
        call { put("$baseUrl/teams/$teamId/members/$profileId") { it(); json(SetRoleRequest(role)) } }.body()

    suspend fun removeMember(teamId: String, profileId: String): SavedTeam =
        call { delete("$baseUrl/teams/$teamId/members/$profileId", it) }.body()

    /** Leaving answers with the team, or with no content when the caller was its last member and it's gone. */
    suspend fun leaveTeam(teamId: String, profileId: String) {
        call { delete("$baseUrl/teams/$teamId/members/$profileId", it) }
    }

    suspend fun newJoinCode(teamId: String): SavedTeam = call { post("$baseUrl/teams/$teamId/join-code", it) }.body()

    suspend fun joinTeam(code: String): SavedTeam = call { post("$baseUrl/teams/join/$code", it) }.body()

    suspend fun requestToJoin(teamId: String): SavedTeam = call { post("$baseUrl/teams/$teamId/join-requests", it) }.body()

    suspend fun cancelJoinRequest(teamId: String): SavedTeam = call { delete("$baseUrl/teams/$teamId/join-requests", it) }.body()

    suspend fun acceptJoinRequest(teamId: String, profileId: String): SavedTeam =
        call { post("$baseUrl/teams/$teamId/join-requests/$profileId", it) }.body()

    suspend fun declineJoinRequest(teamId: String, profileId: String): SavedTeam =
        call { delete("$baseUrl/teams/$teamId/join-requests/$profileId", it) }.body()

    suspend fun teamInsights(teamId: String): TeamInsights =
        call { get("$baseUrl/teams/$teamId/insights", it) }.body()

    suspend fun headToHead(teamId: String, otherId: String): HeadToHead =
        call { get("$baseUrl/teams/$teamId/head-to-head/$otherId", it) }.body()

    suspend fun searchPlayers(query: String): List<PlayerSummary> =
        call { get("$baseUrl/players/search") { it(); parameter("q", query) } }.body()

    suspend fun placeholder(request: AddMemberRequest): PlayerSummary =
        call { post("$baseUrl/players/placeholder") { it(); json(request) } }.body()

    suspend fun claimablePlayers(): List<PlayerSummary> = call { get("$baseUrl/players/claimable", it) }.body()

    suspend fun claimPlayer(request: ClaimRequest): PlayerSummary = call { post("$baseUrl/players/claim") { it(); json(request) } }.body()

    suspend fun myMatches(): List<Match> = call { get("$baseUrl/me/matches", it) }.body()

    suspend fun deleteAccount() {
        call { delete("$baseUrl/me", it) }
    }

    suspend fun contactSupport(request: SupportRequest) {
        call { post("$baseUrl/support") { it(); json(request) } }
    }

    // Reporting and blocking.

    suspend fun report(request: com.harsh.desicrics.api.ReportRequest) {
        call { post("$baseUrl/reports") { it(); json(request) } }
    }

    suspend fun blocked(): List<PlayerSummary> = call { get("$baseUrl/blocks", it) }.body()

    suspend fun setBlocked(profileId: String, blocked: Boolean) {
        val url = "$baseUrl/blocks/$profileId"
        call { if (blocked) put(url, it) else delete(url, it) }
    }

    // Following, the feed, search and notifications.

    suspend fun feedPage(status: String?, last: Match?, scope: String?): List<Match> = call {
        get("$baseUrl/feed/matches") {
            it()
            scope?.let { parameter("scope", it) }
            status?.let { parameter("status", it) }
            last?.let { parameter("before", it.createdAt); parameter("id", it.id) }
        }
    }.body()

    suspend fun feed(): TodayFeed = call { get("$baseUrl/feed", it) }.body()

    suspend fun search(query: String): SearchResults = call { get("$baseUrl/search") { it(); parameter("q", query) } }.body()

    suspend fun playerPage(profileId: String): PlayerPage = call { get("$baseUrl/players/$profileId", it) }.body()

    suspend fun follows(): List<Follow> = call { get("$baseUrl/follows", it) }.body()

    suspend fun setFollowing(type: FollowType, id: String, following: Boolean) {
        val url = "$baseUrl/follows/${type.name.lowercase()}/$id"
        call { if (following) put(url, it) else delete(url, it) }
    }

    suspend fun notifications(): List<Notification> = call { get("$baseUrl/notifications", it) }.body()

    suspend fun markNotificationsRead() {
        call { post("$baseUrl/notifications/read", it) }
    }

    suspend fun savePushToken(token: String) {
        call { put("$baseUrl/me/push-token") { it(); json(PushTokenRequest(token)) } }
    }

    suspend fun removePushToken(token: String) {
        call { delete("$baseUrl/me/push-token") { it(); json(PushTokenRequest(token)) } }
    }

    /**
     * Every scorecard of [matchId] as it changes, over a WebSocket, starting with the current one. Ends (or
     * throws) when the connection drops; the caller decides whether to reconnect.
     */
    fun liveMatch(matchId: String): Flow<MatchDetails> = flow {
        val token = tokens.idToken(forceRefresh = false)
        val url = baseUrl.replaceFirst("http", "ws") + "/matches/$matchId/live"
        http.webSocket(url, request = { token?.let { bearerAuth(it) } }) {
            while (true) emit(receiveDeserialized<MatchDetails>())
        }
    }

    // Tournaments.

    suspend fun myTournaments(): List<TournamentSummary> = call { get("$baseUrl/tournaments/mine", it) }.body()

    suspend fun cities(query: String): List<CitySuggestion> =
        call { get("$baseUrl/cities") { it(); parameter("q", query) } }.body()

    suspend fun openTournaments(city: String): List<TournamentSummary> =
        call { get("$baseUrl/tournaments/open") { it(); parameter("city", city) } }.body()

    suspend fun createTournament(request: CreateTournamentRequest): TournamentDetails =
        call { post("$baseUrl/tournaments") { it(); json(request) } }.body()

    suspend fun tournament(id: String): TournamentDetails = call { get("$baseUrl/tournaments/$id", it) }.body()

    suspend fun enterTeam(id: String, teamId: String, invite: Boolean = false): TournamentDetails =
        call { post("$baseUrl/tournaments/$id/teams") { it(); json(EnterTeamRequest(teamId, invite)) } }.body()

    suspend fun acceptTeamInvite(id: String, teamId: String): TournamentDetails = call { post("$baseUrl/tournaments/$id/teams/$teamId/accept", it) }.body()

    suspend fun withdrawTeam(id: String, teamId: String): TournamentDetails = call { delete("$baseUrl/tournaments/$id/teams/$teamId", it) }.body()

    suspend fun offerSquadPlace(id: String, profileId: String, teamId: String): TournamentDetails =
        call { post("$baseUrl/tournaments/$id/players/$profileId/offers") { it(); json(SquadOfferRequest(teamId)) } }.body()

    suspend fun acceptSquadOffer(id: String, profileId: String, teamId: String): TournamentDetails =
        call { post("$baseUrl/tournaments/$id/players/$profileId/offers/$teamId/accept", it) }.body()

    suspend fun removeSquadOffer(id: String, profileId: String, teamId: String): TournamentDetails =
        call { delete("$baseUrl/tournaments/$id/players/$profileId/offers/$teamId", it) }.body()

    suspend fun acceptPlayerInvite(id: String, profileId: String): TournamentDetails =
        call { post("$baseUrl/tournaments/$id/players/$profileId/accept", it) }.body()

    suspend fun reviewEntry(id: String, teamId: String, confirm: Boolean): TournamentDetails =
        call { put("$baseUrl/tournaments/$id/teams/$teamId") { it(); json(ReviewEntryRequest(confirm)) } }.body()

    suspend fun pickupTeams(id: String, request: PickupTeamsRequest): TournamentDetails =
        call { post("$baseUrl/tournaments/$id/pickup") { it(); json(request) } }.body()

    suspend fun setEntry(id: String, request: EntrySettingsRequest): TournamentDetails =
        call { put("$baseUrl/tournaments/$id/entry") { it(); json(request) } }.body()

    suspend fun addTournamentPlayer(id: String, request: AddTournamentPlayerRequest): TournamentDetails =
        call { post("$baseUrl/tournaments/$id/players") { it(); json(request) } }.body()

    suspend fun placeTournamentPlayer(id: String, profileId: String, teamId: String?): TournamentDetails =
        call { put("$baseUrl/tournaments/$id/players/$profileId") { it(); json(PlacePlayerRequest(teamId)) } }.body()

    suspend fun removeTournamentPlayer(id: String, profileId: String): TournamentDetails =
        call { delete("$baseUrl/tournaments/$id/players/$profileId", it) }.body()

    suspend fun addOrganiser(id: String, profileId: String): TournamentDetails =
        call { post("$baseUrl/tournaments/$id/organisers") { it(); json(AddOrganiserRequest(profileId)) } }.body()

    suspend fun startTournament(id: String): TournamentDetails = call { post("$baseUrl/tournaments/$id/start", it) }.body()

    suspend fun addFixture(id: String, request: CustomFixtureRequest): TournamentDetails =
        call { post("$baseUrl/tournaments/$id/fixtures") { it(); json(request) } }.body()

    suspend fun schedule(matchId: String, scheduledAt: Long?): MatchDetails =
        call { put("$baseUrl/matches/$matchId/schedule") { it(); json(ScheduleRequest(scheduledAt)) } }.body()

    suspend fun startFixture(matchId: String, request: StartFixtureRequest): MatchDetails =
        call { post("$baseUrl/matches/$matchId/start") { it(); json(request) } }.body()

    /** A walkover or call-off for a match that never starts. */
    suspend fun endBeforeStart(matchId: String, request: EndBeforeStartRequest): MatchDetails =
        call { post("$baseUrl/matches/$matchId/end") { it(); json(request) } }.body()

    // Auctions (see core/.../api/AuctionApi.kt).

    /** Null when the tournament has no auction yet. */
    suspend fun tournamentAuction(tournamentId: String): AuctionDetails? = try {
        call { get("$baseUrl/tournaments/$tournamentId/auction", it) }.body()
    } catch (e: ApiException) {
        if (e.status == HttpStatusCode.NotFound) null else throw e
    }

    suspend fun createAuction(tournamentId: String, settings: AuctionSettings): AuctionDetails =
        call { post("$baseUrl/tournaments/$tournamentId/auction") { it(); json(CreateAuctionRequest(settings)) } }.body()

    suspend fun auction(auctionId: String): AuctionDetails = call { get("$baseUrl/auctions/$auctionId", it) }.body()

    suspend fun updateAuctionSettings(auctionId: String, settings: AuctionSettings): AuctionDetails =
        call { put("$baseUrl/auctions/$auctionId/settings") { it(); json(settings) } }.body()

    suspend fun addAuctionPlayer(auctionId: String, request: AddAuctionPlayerRequest): AuctionDetails =
        call { post("$baseUrl/auctions/$auctionId/players") { it(); json(request) } }.body()

    /** Also accepts a player's request to join the pool. */
    suspend fun updateAuctionPlayer(auctionId: String, profileId: String, request: AuctionPlayerRequest): AuctionDetails =
        call { put("$baseUrl/auctions/$auctionId/players/$profileId") { it(); json(request) } }.body()

    /** Also declines a request. */
    suspend fun removeAuctionPlayer(auctionId: String, profileId: String): AuctionDetails =
        call { delete("$baseUrl/auctions/$auctionId/players/$profileId", it) }.body()

    /** The caller asks to be in the pool, or withdraws. */
    suspend fun setAuctionRequest(auctionId: String, requested: Boolean): AuctionDetails {
        val url = "$baseUrl/auctions/$auctionId/requests"
        return call { if (requested) post(url, it) else delete(url, it) }.body()
    }

    suspend fun startAuction(auctionId: String): AuctionDetails = auctionAction(auctionId, "start")

    /** Brings [profileId] up, or whoever is next when null. */
    suspend fun nextAuctionPlayer(auctionId: String, profileId: String? = null): AuctionDetails =
        call { post("$baseUrl/auctions/$auctionId/next") { it(); json(NextPlayerRequest(profileId)) } }.body()

    /** Without an [amount], the least the next bid can be (the hall's tap-a-team). */
    suspend fun bid(auctionId: String, teamId: String, amount: Int? = null): AuctionDetails =
        call { post("$baseUrl/auctions/$auctionId/bids") { it(); json(BidRequest(teamId, amount)) } }.body()

    suspend fun sellAuctionPlayer(auctionId: String): AuctionDetails = auctionAction(auctionId, "sold")

    suspend fun passAuctionPlayer(auctionId: String): AuctionDetails = auctionAction(auctionId, "unsold")

    suspend fun undoAuction(auctionId: String): AuctionDetails = auctionAction(auctionId, "undo")

    suspend fun pauseAuction(auctionId: String): AuctionDetails = auctionAction(auctionId, "pause")

    suspend fun resumeAuction(auctionId: String): AuctionDetails = auctionAction(auctionId, "resume")

    suspend fun reverseSale(auctionId: String, profileId: String): AuctionDetails =
        call { post("$baseUrl/auctions/$auctionId/reverse") { it(); json(ReverseSaleRequest(profileId)) } }.body()

    /** Ends the auction; sold players join their teams. */
    suspend fun finishAuction(auctionId: String): AuctionDetails = auctionAction(auctionId, "finish")

    private suspend fun auctionAction(auctionId: String, action: String): AuctionDetails =
        call { post("$baseUrl/auctions/$auctionId/$action", it) }.body()

    /**
     * The auction room as it changes, over a WebSocket, starting with its current state. Ends (or throws) when
     * the connection drops; the caller decides whether to reconnect. Count the clock down from
     * [AuctionDetails.lotEndsAt] against [AuctionDetails.serverTime], not the phone's clock.
     */
    fun liveAuction(auctionId: String): Flow<AuctionDetails> = flow {
        val token = tokens.idToken(forceRefresh = false)
        val url = baseUrl.replaceFirst("http", "ws") + "/auctions/$auctionId/live"
        http.webSocket(url, request = { token?.let { bearerAuth(it) } }) {
            while (true) emit(receiveDeserialized<AuctionDetails>())
        }
    }

    // Stats.

    suspend fun playerStats(profileId: String, season: Int?, format: FormatFilter): CareerStats =
        call { get("$baseUrl/players/$profileId/stats") { it(); season?.let { s -> parameter("season", s); parameter("tz", seasonZone()) }; parameter("format", format.name) } }.body()

    suspend fun compare(a: String, b: String, season: Int?, format: FormatFilter): List<CareerStats> =
        call {
            get("$baseUrl/stats/compare") {
                it(); parameter("a", a); parameter("b", b); season?.let { s -> parameter("season", s); parameter("tz", seasonZone()) }; parameter("format", format.name)
            }
        }.body()

    suspend fun leaderboard(scope: LeaderboardScope, id: String?, metric: LeaderboardMetric, season: Int?): List<LeaderboardRow> =
        call {
            get("$baseUrl/leaderboards") {
                it(); parameter("scope", scope.name); id?.let { v -> parameter("id", v) }; parameter("metric", metric.name)
                season?.let { s -> parameter("season", s); parameter("tz", seasonZone()) }
            }
        }.body()

    suspend fun uploadProfilePhoto(jpeg: ByteArray): UserProfile =
        call { put("$baseUrl/me/photo") { it(); contentType(ContentType.Image.JPEG); setBody(jpeg) } }.body()

    suspend fun uploadTeamLogo(teamId: String, jpeg: ByteArray): SavedTeam =
        call { put("$baseUrl/teams/$teamId/logo") { it(); contentType(ContentType.Image.JPEG); setBody(jpeg) } }.body()

    // Community.

    suspend fun lookingFor(city: String, kind: LookingForKind?): List<LookingForPost> =
        call { get("$baseUrl/looking-for") { it(); parameter("city", city); kind?.let { k -> parameter("kind", k.name) } } }.body()

    suspend fun myLookingFor(): List<LookingForPost> = call { get("$baseUrl/looking-for/mine", it) }.body()

    suspend fun postLookingFor(request: LookingForRequest): LookingForPost = call { post("$baseUrl/looking-for") { it(); json(request) } }.body()

    suspend fun respond(postId: String, request: RespondRequest): LookingForPost =
        call { post("$baseUrl/looking-for/$postId/responses") { it(); json(request) } }.body()

    suspend fun closeLookingFor(postId: String): LookingForPost = call { post("$baseUrl/looking-for/$postId/close", it) }.body()

    suspend fun directory(city: String, kind: DirectoryKind?): List<DirectoryEntry> =
        call { get("$baseUrl/directory") { it(); parameter("city", city); kind?.let { k -> parameter("kind", k.name) } } }.body()

    suspend fun addDirectoryEntry(request: DirectoryRequest): DirectoryEntry = call { post("$baseUrl/directory") { it(); json(request) } }.body()

    suspend fun removeDirectoryEntry(id: String) {
        call { delete("$baseUrl/directory/$id", it) }
    }

    suspend fun teamRankings(city: String): List<TeamRanking> = call { get("$baseUrl/rankings/teams") { it(); parameter("city", city) } }.body()

    suspend fun playerRankings(city: String): List<PlayerRanking> = call { get("$baseUrl/rankings/players") { it(); parameter("city", city) } }.body()

    /** Removes the latest ball or event. */
    suspend fun undoLast(matchId: String): MatchDetails =
        call { delete("$baseUrl/matches/$matchId/last", it) }.body()

    /**
     * Sends a request with the user's ID token, retrying once with a fresh token if the cached one has
     * expired. [send] receives a block that adds the auth header; call it inside the request builder.
     */
    private suspend fun call(send: suspend HttpClient.(authorize: HttpRequestBuilder.() -> Unit) -> HttpResponse): HttpResponse {
        suspend fun attempt(forceRefresh: Boolean): HttpResponse {
            val token = tokens.idToken(forceRefresh)
            return http.send { token?.let { bearerAuth(it) } }
        }
        var response = attempt(forceRefresh = false)
        if (response.status == HttpStatusCode.Unauthorized) response = attempt(forceRefresh = true)
        if (!response.status.isSuccess()) {
            val message = runCatching { response.body<ApiError>().message }.getOrNull()
            throw ApiException(response.status, message ?: "Request failed (${response.status.value})")
        }
        return response
    }

    /** The phone's time zone, so the server counts a season as the same year the app's season pills show. */
    private fun seasonZone(): String = kotlinx.datetime.TimeZone.currentSystemDefault().id

    private inline fun <reified T> HttpRequestBuilder.json(body: T) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }
}
