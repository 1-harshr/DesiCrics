package com.harsh.desicrics

import com.harsh.desicrics.api.DirectoryRequest
import com.harsh.desicrics.api.LookingForRequest
import com.harsh.desicrics.api.ReportReason
import com.harsh.desicrics.api.ReportRequest
import com.harsh.desicrics.api.ReportTarget
import com.harsh.desicrics.api.RespondRequest
import com.harsh.desicrics.api.SetRoleRequest
import com.harsh.desicrics.api.SquadPlayer
import com.harsh.desicrics.api.SquadRequest
import com.harsh.desicrics.api.TeamRequest
import com.harsh.desicrics.model.Delivery
import com.harsh.desicrics.model.DirectoryEntry
import com.harsh.desicrics.model.DirectoryKind
import com.harsh.desicrics.model.DismissalKind
import com.harsh.desicrics.model.LookingForKind
import com.harsh.desicrics.model.LookingForPost
import com.harsh.desicrics.model.Notification
import com.harsh.desicrics.model.NotificationKind
import com.harsh.desicrics.model.OverlayScore
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.SavedTeam
import com.harsh.desicrics.model.TeamRole
import com.harsh.desicrics.model.TeamInsights
import com.harsh.desicrics.model.TeamRanking
import com.harsh.desicrics.model.Wicket
import com.harsh.desicrics.model.WinRecord
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommunityTest {

    private val tomorrow = System.currentTimeMillis() + 24 * 60 * 60 * 1000L

    @Test
    fun lookingForAnOpponent() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("dev", name = "Dev")
        val team = client.post("/teams") { bearerAuth("test-asha"); jsonBody(TeamRequest("Strikers", "Pune")) }.body<SavedTeam>()
        // Only a team's admins post for it.
        val notAdmin = client.post("/looking-for") { bearerAuth("test-dev"); jsonBody(LookingForRequest(LookingForKind.OPPONENT, "Pune", tomorrow, teamId = team.id)) }
        assertEquals(HttpStatusCode.Forbidden, notAdmin.status)
        val post = client.post("/looking-for") {
            bearerAuth("test-asha")
            jsonBody(LookingForRequest(LookingForKind.OPPONENT, "Pune", tomorrow, "Tennis ball, 10 overs, Sunday morning", team.id))
        }.body<LookingForPost>()
        assertEquals("Strikers", post.team?.name)

        val open = client.get("/looking-for?city=pune") { bearerAuth("test-dev") }.body<List<LookingForPost>>()
        assertEquals(listOf(post.id), open.map { it.id })
        assertTrue(client.get("/looking-for?city=pune&kind=umpire") { bearerAuth("test-dev") }.body<List<LookingForPost>>().isEmpty())

        val answered = client.post("/looking-for/${post.id}/responses") { bearerAuth("test-dev"); jsonBody(RespondRequest("We're in!", "9123456789")) }
        assertEquals(1, answered.body<LookingForPost>().responseCount)
        // Responses stay private to the author, once per person, and not on your own post.
        assertTrue(answered.body<LookingForPost>().responses.isEmpty())
        assertTrue(answered.body<LookingForPost>().responded)
        // The list remembers the reply for whoever sent it, and only for them.
        assertTrue(client.get("/looking-for?city=pune") { bearerAuth("test-dev") }.body<List<LookingForPost>>().single().responded)
        assertFalse(client.get("/looking-for?city=pune") { bearerAuth("test-asha") }.body<List<LookingForPost>>().single().responded)
        assertEquals(HttpStatusCode.Conflict, client.post("/looking-for/${post.id}/responses") { bearerAuth("test-dev"); jsonBody(RespondRequest("Again", "9123456789")) }.status)
        assertEquals(HttpStatusCode.BadRequest, client.post("/looking-for/${post.id}/responses") { bearerAuth("test-asha"); jsonBody(RespondRequest("Me", "9123456789")) }.status)
        val mine = client.get("/looking-for/mine") { bearerAuth("test-asha") }.body<List<LookingForPost>>().single()
        assertEquals("We're in!", mine.responses.single().message)
        assertEquals("9123456789", mine.responses.single().phone)

        assertEquals(HttpStatusCode.Forbidden, client.post("/looking-for/${post.id}/close") { bearerAuth("test-dev") }.status)
        client.post("/looking-for/${post.id}/close") { bearerAuth("test-asha") }
        assertTrue(client.get("/looking-for?city=Pune") { bearerAuth("test-dev") }.body<List<LookingForPost>>().isEmpty())
    }

    @Test
    fun aTeamsAdminsRunItsPosts() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("arjun", name = "Arjun")
        client.setUpProfile("dev", name = "Dev")
        val team = client.post("/teams") { bearerAuth("test-asha"); jsonBody(TeamRequest("Kothrud Kings", "Pune")) }.body<SavedTeam>()
        client.post("/teams/join/${team.joinCode}") { bearerAuth("test-arjun") }
        client.put("/teams/${team.id}/members/arjun") { bearerAuth("test-asha"); jsonBody(SetRoleRequest(TeamRole.ADMIN)) }
        val post = client.post("/looking-for") {
            bearerAuth("test-asha")
            jsonBody(LookingForRequest(LookingForKind.OPPONENT, "Pune", tomorrow, teamId = team.id))
        }.body<LookingForPost>()
        client.post("/looking-for/${post.id}/responses") { bearerAuth("test-dev"); jsonBody(RespondRequest("We're in!", "9123456789")) }

        // Everyone who runs the post hears about the reply, and the replier doesn't (#241).
        for (admin in listOf("asha", "arjun")) {
            val reply = client.get("/notifications") { bearerAuth("test-$admin") }.body<List<Notification>>()
                .single { it.kind == NotificationKind.LOOKING_FOR_REPLY }
            assertEquals("Dev" to post.id, reply.playerName to reply.detail)
            assertNull(reply.teamId)
        }
        assertTrue(client.get("/notifications") { bearerAuth("test-dev") }.body<List<Notification>>().none { it.kind == NotificationKind.LOOKING_FOR_REPLY })

        // Another admin of the team sees the replies, can't answer it, and can close it.
        val mine = client.get("/looking-for/mine") { bearerAuth("test-arjun") }.body<List<LookingForPost>>().single()
        assertEquals("9123456789", mine.responses.single().phone)
        assertEquals(HttpStatusCode.BadRequest, client.post("/looking-for/${post.id}/responses") { bearerAuth("test-arjun"); jsonBody(RespondRequest("Me", "9123456789")) }.status)
        assertEquals(HttpStatusCode.OK, client.post("/looking-for/${post.id}/close") { bearerAuth("test-arjun") }.status)
        // Someone who isn't an admin doesn't.
        assertTrue(client.get("/looking-for/mine") { bearerAuth("test-dev") }.body<List<LookingForPost>>().isEmpty())
    }

    @Test
    fun aBlockHidesBothPeopleFromEachOther() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("dev", name = "Dev")
        val post = client.post("/looking-for") { bearerAuth("test-asha"); jsonBody(LookingForRequest(LookingForKind.OPPONENT, "Pune", tomorrow)) }.body<LookingForPost>()
        client.post("/looking-for/${post.id}/responses") { bearerAuth("test-dev"); jsonBody(RespondRequest("Rude", "9123456789")) }
        client.post("/directory") { bearerAuth("test-dev"); jsonBody(DirectoryRequest(DirectoryKind.UMPIRE, "Ravi", "Pune", "9876543210")) }
        suspend fun entries(uid: String) = client.get("/directory?city=Pune") { bearerAuth("test-$uid") }.body<List<DirectoryEntry>>()
        suspend fun posts(uid: String) = client.get("/looking-for?city=Pune") { bearerAuth("test-$uid") }.body<List<LookingForPost>>()
        assertEquals(1, entries("asha").size)

        // Twice is as good as once, and nobody blocks themselves.
        repeat(2) { assertEquals(HttpStatusCode.NoContent, client.put("/blocks/dev") { bearerAuth("test-asha") }.status) }
        assertEquals(HttpStatusCode.BadRequest, client.put("/blocks/asha") { bearerAuth("test-asha") }.status)
        assertEquals(listOf("Dev"), client.get("/blocks") { bearerAuth("test-asha") }.body<List<PlayerSummary>>().map { it.name })
        assertTrue(client.get("/blocks") { bearerAuth("test-dev") }.body<List<PlayerSummary>>().isEmpty())

        assertTrue(entries("asha").isEmpty())
        assertTrue(posts("dev").isEmpty())
        val mine = client.get("/looking-for/mine") { bearerAuth("test-asha") }.body<List<LookingForPost>>().single()
        assertEquals(0 to 0, mine.responses.size to mine.responseCount)
        assertEquals(HttpStatusCode.NotFound, client.post("/looking-for/${post.id}/responses") { bearerAuth("test-dev"); jsonBody(RespondRequest("Again", "9123456789")) }.status)

        client.delete("/blocks/dev") { bearerAuth("test-asha") }
        assertEquals(1, entries("asha").size)
        assertEquals(1, posts("dev").size)
    }

    @Test
    fun reportingSomethingThatExists() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("dev", name = "Dev")
        suspend fun report(target: ReportTarget, id: String, note: String = "") =
            client.post("/reports") { bearerAuth("test-asha"); jsonBody(ReportRequest(target, id, ReportReason.ABUSE, note)) }.status
        assertEquals(HttpStatusCode.NoContent, report(ReportTarget.PLAYER, "dev", "Abusive replies"))
        assertEquals(HttpStatusCode.NotFound, report(ReportTarget.TEAM, "nope"))
        assertEquals(HttpStatusCode.BadRequest, report(ReportTarget.PLAYER, "dev", "x".repeat(1001)))
        assertEquals(HttpStatusCode.Unauthorized, client.post("/reports") { jsonBody(ReportRequest(ReportTarget.PLAYER, "dev", ReportReason.SPAM)) }.status)
    }

    @Test
    fun deletingAnAccountRemovesItsDirectoryEntries() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("dev", name = "Dev")
        client.post("/directory") { bearerAuth("test-dev"); jsonBody(DirectoryRequest(DirectoryKind.UMPIRE, "Ravi", "Pune", "9876543210")) }
        client.put("/blocks/dev") { bearerAuth("test-asha") }
        assertEquals(HttpStatusCode.NoContent, client.delete("/me") { bearerAuth("test-dev") }.status)
        assertTrue(client.get("/blocks") { bearerAuth("test-asha") }.body<List<PlayerSummary>>().isEmpty())
        assertTrue(client.get("/directory?city=Pune") { bearerAuth("test-asha") }.body<List<DirectoryEntry>>().isEmpty())
    }

    @Test
    fun pastDaysAreRejected() = apiTest { client ->
        client.setUpProfile("asha")
        val india = ZoneId.of("Asia/Kolkata")
        val day = { offset: Long -> LocalDate.now(india).plusDays(offset).atStartOfDay(india).toInstant().toEpochMilli() }
        val past = client.post("/looking-for") { bearerAuth("test-asha"); jsonBody(LookingForRequest(LookingForKind.PLAYER, "Pune", day(-2))) }
        assertEquals(HttpStatusCode.BadRequest, past.status)
        assertEquals(HttpStatusCode.BadRequest, client.post("/looking-for") { bearerAuth("test-asha"); jsonBody(LookingForRequest(LookingForKind.PLAYER, "Pune", 1_000L)) }.status)
        // Today, as the app sends it (midnight in the phone's time zone, hours before UTC midnight), is listed.
        val today = client.post("/looking-for") { bearerAuth("test-asha"); jsonBody(LookingForRequest(LookingForKind.PLAYER, "Pune", day(0))) }.body<LookingForPost>()
        assertEquals(listOf(today.id), client.get("/looking-for?city=Pune") { bearerAuth("test-asha") }.body<List<LookingForPost>>().map { it.id })
    }

    @Test
    fun directoryOfGroundsUmpiresAndScorers() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("dev", name = "Dev")
        val ground = client.post("/directory") {
            bearerAuth("test-asha")
            jsonBody(DirectoryRequest(DirectoryKind.GROUND, "Oval Maidan", "Mumbai", notes = "Book at the gate"))
        }.body<DirectoryEntry>()
        client.post("/directory") { bearerAuth("test-dev"); jsonBody(DirectoryRequest(DirectoryKind.UMPIRE, "Ravi", "Mumbai", "9876543210")) }
        val shortNumber = client.post("/directory") { bearerAuth("test-dev"); jsonBody(DirectoryRequest(DirectoryKind.SCORER, "QA", "Mumbai", "12")) }
        assertEquals(HttpStatusCode.BadRequest, shortNumber.status)
        assertTrue("10-digit" in shortNumber.bodyAsText())
        assertEquals(HttpStatusCode.BadRequest, client.post("/directory") { bearerAuth("test-dev"); jsonBody(DirectoryRequest(DirectoryKind.SCORER, "QA", "Mumbai", "129876512345")) }.status)
        assertEquals(2, client.get("/directory?city=mumbai") { bearerAuth("test-dev") }.body<List<DirectoryEntry>>().size)
        assertEquals(listOf("Oval Maidan"), client.get("/directory?city=mumbai&kind=ground") { bearerAuth("test-dev") }.body<List<DirectoryEntry>>().map { it.name })
        assertEquals(HttpStatusCode.Forbidden, client.delete("/directory/${ground.id}") { bearerAuth("test-dev") }.status)
        assertEquals(HttpStatusCode.NoContent, client.delete("/directory/${ground.id}") { bearerAuth("test-asha") }.status)
    }

    /** Saved team [winner] beats [loser] in a one-over match: four runs, then both sides bowled out. */
    private suspend fun HttpClient.win(winner: SavedTeam, loser: SavedTeam) {
        val match = createMatch(
            "asha",
            teamA = SquadRequest(winner.name, listOf(SquadPlayer("${winner.name} 1"), SquadPlayer("${winner.name} 2")), teamId = winner.id),
            teamB = SquadRequest(loser.name, listOf(SquadPlayer("${loser.name} 1"), SquadPlayer("${loser.name} 2")), teamId = loser.id),
        ).match
        val (a1, a2) = match.teamA.players
        val (b1, b2) = match.teamB.players
        record("asha", match.id, Delivery(0, 1, a1.id, a2.id, b1.id, runsOffBat = 4))
        record("asha", match.id, Delivery(1, 1, a1.id, a2.id, b1.id, wicket = Wicket(DismissalKind.BOWLED, a1.id)))
        record("asha", match.id, Delivery(2, 2, b1.id, b2.id, a1.id, wicket = Wicket(DismissalKind.BOWLED, b1.id)))
    }

    @Test
    fun cityTeamRankingsByElo() = apiTest { client ->
        client.setUpProfile("asha")
        val teams = listOf("Andheri", "Bandra", "Colaba").map { client.post("/teams") { bearerAuth("test-asha"); jsonBody(TeamRequest(it, "Mumbai")) }.body<SavedTeam>() }
        val (andheri, bandra, colaba) = teams
        client.win(andheri, bandra)
        client.win(andheri, colaba)
        client.win(bandra, colaba)
        val ranked = client.get("/rankings/teams?city=Mumbai") { bearerAuth("test-asha") }.body<List<TeamRanking>>()
        assertEquals(listOf("Andheri", "Bandra", "Colaba"), ranked.map { it.team.name })
        assertTrue(ranked.first().rating > 1000 && ranked.last().rating < 1000)
        assertEquals(2, ranked.first().played)
    }

    @Test
    fun teamInsightsForAdmins() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("dev", name = "Dev")
        val (strikers, royals) = listOf("Strikers", "Royals").map { client.post("/teams") { bearerAuth("test-asha"); jsonBody(TeamRequest(it, "Pune")) }.body<SavedTeam>() }
        client.win(strikers, royals)
        client.win(royals, strikers)
        client.win(strikers, royals)
        // The organiser view is for a team's admins.
        assertEquals(HttpStatusCode.Forbidden, client.get("/teams/${strikers.id}/insights") { bearerAuth("test-dev") }.status)
        val insights = client.get("/teams/${strikers.id}/insights") { bearerAuth("test-asha") }.body<TeamInsights>()
        assertEquals(3, insights.played)
        assertEquals(2, insights.won)
        assertEquals(WinRecord(2, 2), insights.battingFirst)
        assertEquals(WinRecord(1, 0), insights.chasing)
        assertEquals(mapOf(DismissalKind.BOWLED to 3), insights.howOut)
        assertEquals(8, insights.topRunScorers.single().value)
    }

    @Test
    fun streamOverlayIsPublic() = apiTest { client ->
        client.setUpProfile("asha")
        val match = client.createMatch("asha").match
        val (a1, a2) = match.teamA.players
        val b1 = match.teamB.players.first()
        client.record("asha", match.id, Delivery(0, 1, a1.id, a2.id, b1.id, runsOffBat = 6))
        val score = client.get("/m/${match.id}/overlay.json").body<OverlayScore>()
        assertEquals("6/0", score.score)
        assertEquals(listOf("6"), score.thisOver)
        assertEquals("Asha 6 (1)", score.striker)
        assertTrue(client.get("/overlay/${match.id}").bodyAsText().contains("/m/${match.id}/overlay.json"))
        assertEquals(HttpStatusCode.NotFound, client.get("/overlay/nope").status)
    }
}
