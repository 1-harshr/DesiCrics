package com.harsh.desicrics

import io.ktor.http.contentType
import io.ktor.http.ContentType
import io.ktor.client.request.setBody
import io.ktor.client.request.delete
import com.harsh.desicrics.model.MatchEvent
import com.harsh.desicrics.model.MatchResult
import com.harsh.desicrics.model.AbandonReason
import com.harsh.desicrics.model.MatchEnding
import com.harsh.desicrics.api.PushTokenRequest
import com.harsh.desicrics.api.EndBeforeStartRequest
import com.harsh.desicrics.api.TournamentError
import com.harsh.desicrics.api.AddTournamentPlayerRequest
import com.harsh.desicrics.api.CreateTournamentRequest
import com.harsh.desicrics.api.EnterTeamRequest
import com.harsh.desicrics.api.EntrySettingsRequest
import com.harsh.desicrics.api.PickupTeamsRequest
import com.harsh.desicrics.api.PlacePlayerRequest
import com.harsh.desicrics.api.MatchDetails
import com.harsh.desicrics.api.ReviewEntryRequest
import com.harsh.desicrics.api.ScheduleRequest
import com.harsh.desicrics.api.SquadOfferRequest
import com.harsh.desicrics.api.SquadPlayer
import com.harsh.desicrics.api.SquadRequest
import com.harsh.desicrics.api.StartFixtureRequest
import com.harsh.desicrics.api.TeamRequest
import com.harsh.desicrics.api.AddMemberRequest
import com.harsh.desicrics.api.ClaimRequest
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.SquadOffer
import com.harsh.desicrics.model.Delivery
import com.harsh.desicrics.model.DismissalKind
import com.harsh.desicrics.model.EntryPolicy
import com.harsh.desicrics.model.EntryStatus
import com.harsh.desicrics.model.PoolMode
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchStatus
import com.harsh.desicrics.model.Notification
import com.harsh.desicrics.model.NotificationKind
import com.harsh.desicrics.model.SavedTeam
import com.harsh.desicrics.model.Stage
import com.harsh.desicrics.model.Team
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.TossDecision
import com.harsh.desicrics.model.TournamentDetails
import com.harsh.desicrics.model.TournamentFormat
import com.harsh.desicrics.model.TournamentSummary
import com.harsh.desicrics.model.TodayFeed
import com.harsh.desicrics.model.Wicket
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TournamentsTest {

    private suspend fun HttpClient.team(uid: String, name: String): SavedTeam =
        post("/teams") { bearerAuth("test-$uid"); jsonBody(TeamRequest(name)) }.body()

    private suspend fun HttpClient.tournament(uid: String, request: CreateTournamentRequest): TournamentDetails =
        post("/tournaments") { bearerAuth("test-$uid"); jsonBody(request) }.body()

    private suspend fun HttpClient.details(id: String): TournamentDetails = get("/tournaments/$id") { bearerAuth("test-asha") }.body()

    private suspend fun HttpClient.enter(uid: String, tournamentId: String, teamId: String) =
        post("/tournaments/$tournamentId/teams") { bearerAuth("test-$uid"); jsonBody(EnterTeamRequest(teamId)) }

    private suspend fun HttpClient.addPlayer(uid: String, tournamentId: String, request: AddTournamentPlayerRequest = AddTournamentPlayerRequest()) =
        post("/tournaments/$tournamentId/players") { bearerAuth("test-$uid"); jsonBody(request) }

    private suspend fun HttpClient.place(uid: String, tournamentId: String, profileId: String, teamId: String?) =
        put("/tournaments/$tournamentId/players/$profileId") { bearerAuth("test-$uid"); jsonBody(PlacePlayerRequest(teamId)) }

    private suspend fun HttpClient.inbox(uid: String): List<Notification> = get("/notifications") { bearerAuth("test-$uid") }.body()

    /**
     * Starts [fixture] with two-player squads and plays it out in three balls: side A makes 4 and is bowled,
     * then side B is bowled first ball (A wins) or hits a four (B wins).
     */
    private suspend fun HttpClient.playFixture(fixture: Match, aWins: Boolean) {
        val squad = { side: TeamSide ->
            val team = fixture.team(side)
            SquadRequest(team.name, listOf(SquadPlayer("${team.name} 1"), SquadPlayer("${team.name} 2")), teamId = team.teamId)
        }
        val started = post("/matches/${fixture.id}/start") {
            bearerAuth("test-asha")
            jsonBody(StartFixtureRequest(squad(TeamSide.A), squad(TeamSide.B), TeamSide.A, TossDecision.BAT))
        }.body<MatchDetails>().match
        val (a1, a2) = started.teamA.players
        val (b1, b2) = started.teamB.players
        record("asha", started.id, Delivery(0, 1, a1.id, a2.id, b1.id, runsOffBat = 4))
        record("asha", started.id, Delivery(1, 1, a1.id, a2.id, b1.id, wicket = Wicket(DismissalKind.BOWLED, a1.id)))
        val last = if (aWins) Delivery(2, 2, b1.id, b2.id, a1.id, wicket = Wicket(DismissalKind.BOWLED, b1.id))
        else Delivery(2, 2, b1.id, b2.id, a1.id, runsOffBat = 6)
        assertEquals(HttpStatusCode.OK, record("asha", started.id, last).status)
    }

    @Test
    fun aKnockoutRunsFromEntriesToChampion() = apiTest { client ->
        client.setUpProfile("asha")
        val teams = (1..4).map { client.team("asha", "Team $it") }
        val cup = client.tournament("asha", CreateTournamentRequest("Weekend Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 1))
        teams.forEach { client.enter("asha", cup.tournament.id, it.id) }
        assertEquals(HttpStatusCode.Conflict, client.enter("asha", cup.tournament.id, teams[0].id).status)

        val started = client.post("/tournaments/${cup.tournament.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>()
        // Seeds 1v4 and 2v3, scheduled until someone starts them.
        assertEquals(listOf("Team 1" to "Team 4", "Team 2" to "Team 3"), started.fixtures.map { it.teamA.name to it.teamB.name })
        assertTrue(started.fixtures.all { it.status == MatchStatus.SCHEDULED && it.fixture!!.stage == Stage.SEMIFINAL })
        // A fixture without squads isn't over just because nobody's batting.
        val unstarted = client.get("/matches/${started.fixtures[0].id}") { bearerAuth("test-asha") }.body<MatchDetails>()
        assertEquals(MatchStatus.SCHEDULED, unstarted.match.status)

        client.playFixture(started.fixtures[0], aWins = true)
        // The final waits for the other semi.
        assertEquals(2, client.details(cup.tournament.id).fixtures.size)
        client.playFixture(started.fixtures[1], aWins = false)

        val withFinal = client.details(cup.tournament.id)
        val final = withFinal.fixtures.single { it.fixture!!.stage == Stage.FINAL }
        assertEquals("Team 1" to "Team 3", final.teamA.name to final.teamB.name)
        assertNull(withFinal.championId)
        client.playFixture(final, aWins = false)

        val done = client.details(cup.tournament.id)
        assertEquals(teams[2].id, done.championId)
        assertEquals(3, done.fixtures.size)
        // Team 1 and Team 3 batters made fours; Team 3 also hit sixes.
        assertTrue(done.keyStats.mostSixes.first().team == "Team 3")
        val page = client.get("/t/${cup.tournament.id}").bodyAsText()
        assertTrue(page.contains("<meta property=\"og:title\" content=\"Weekend Cup\">"))
        assertTrue(page.contains("Won by Team 3\">"))

        // The web app's public JSON, for anyone with the link, without account IDs.
        val public = client.get("/public/tournaments/${cup.tournament.id}").body<TournamentDetails>()
        assertEquals(teams[2].id, public.championId)
        assertEquals("", public.tournament.createdBy)
        assertTrue(public.tournament.organisers.isNotEmpty() && public.tournament.organisers.all { it.uid.isEmpty() })
        assertTrue(public.fixtures.all { it.createdBy.isEmpty() && it.scorerUid.isEmpty() })
    }

    @Test
    fun homeListsABigLeagueFromMatchdayOne() = apiTest { client ->
        // #198: ten teams make 45 fixtures over 9 matchdays at once, more than a feed's newest-made window.
        client.setUpProfile("asha")
        val teams = (1..10).map { client.team("asha", "Team $it") }
        val league = client.tournament("asha", CreateTournamentRequest("Big League", format = TournamentFormat.ROUND_ROBIN, oversPerInnings = 1))
        teams.forEach { client.enter("asha", league.tournament.id, it.id) }
        val started = client.post("/tournaments/${league.tournament.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>()
        assertEquals(45, started.fixtures.size)
        fun List<Match>.rounds() = map { it.fixture!!.round }
        val feed = client.get("/feed") { bearerAuth("test-asha") }.body<TodayFeed>()
        // The organiser's own fixtures, under "Your matches", in playing order.
        assertEquals(45, feed.mine.size)
        assertEquals(feed.mine.rounds().sorted(), feed.mine.rounds())
        assertEquals(1, feed.mine.first().fixture!!.round)
        assertEquals(1, feed.upcoming.first().fixture!!.round)
        // The web Home's 30 start at Matchday 1 too.
        val public = client.get("/public/feed").body<TodayFeed>().upcoming
        assertEquals(30, public.size)
        assertEquals(public.rounds().sorted(), public.rounds())
        assertEquals(1, public.first().fixture!!.round)
    }

    @Test
    fun homeKeepsMatchdayOneWhenTheOrganisersOwnFixturesOutrunTheWindow() = apiTest { client ->
        // #198: fifteen teams make 105 fixtures, more than the 100 newest of the organiser's own that Home loads.
        client.setUpProfile("asha")
        val teams = (1..15).map { client.team("asha", "Team $it") }
        val league = client.tournament("asha", CreateTournamentRequest("Huge League", format = TournamentFormat.ROUND_ROBIN, oversPerInnings = 1))
        teams.forEach { client.enter("asha", league.tournament.id, it.id) }
        val started = client.post("/tournaments/${league.tournament.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>()
        assertEquals(105, started.fixtures.size)
        val mine = client.get("/feed") { bearerAuth("test-asha") }.body<TodayFeed>().mine
        val rounds = mine.map { it.fixture!!.round }
        assertEquals(rounds.sorted(), rounds)
        assertEquals(1, rounds.first())
        assertEquals(started.fixtures.count { it.fixture!!.round == 1 }, rounds.count { it == 1 })
    }

    @Test
    fun lastSquadSkipsFixturesNotStartedYet() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("dev", name = "Dev")
        val teams = (1..3).map { client.team("asha", "Team $it") }
        client.post("/teams/${teams[0].id}/members") { bearerAuth("test-asha"); jsonBody(AddMemberRequest(profileId = "dev")) }
        val league = client.tournament("asha", CreateTournamentRequest("Sunday League", format = TournamentFormat.ROUND_ROBIN, oversPerInnings = 1))
        teams.forEach { client.enter("asha", league.tournament.id, it.id) }
        // Every matchday is made at once, so Team 1 has a later fixture with no players yet.
        val fixtures = client.post("/tournaments/${league.tournament.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>().fixtures
        val (first, later) = fixtures.filter { teams[0].id in listOf(it.teamA.teamId, it.teamB.teamId) }
        suspend fun play(fixture: Match, profileId: String): HttpStatusCode {
            val side = if (fixture.teamA.teamId == teams[0].id) TeamSide.A else TeamSide.B
            val squad = { s: TeamSide ->
                val team = fixture.team(s)
                if (s == side) SquadRequest(team.name, listOf(SquadPlayer(profileId, profileId), SquadPlayer("Guest")), teamId = team.teamId)
                else SquadRequest(team.name, listOf(SquadPlayer("X"), SquadPlayer("Y")), teamId = team.teamId)
            }
            return client.post("/matches/${fixture.id}/start") {
                bearerAuth("test-asha")
                jsonBody(StartFixtureRequest(squad(TeamSide.A), squad(TeamSide.B), TeamSide.A, TossDecision.BAT))
            }.status
        }
        suspend fun lastSquad() = client.get("/teams/${teams[0].id}") { bearerAuth("test-asha") }.body<SavedTeam>().lastSquad
        assertEquals(HttpStatusCode.OK, play(first, "asha"))

        // It used to look only at the newest match made, a later matchday with nobody in it, so the app ticked everyone (#243).
        assertEquals(listOf("asha"), lastSquad())

        // Once the later matchday is played too, its squad is the last one, even if both were made in the same millisecond.
        assertEquals(HttpStatusCode.OK, play(later, "dev"))
        assertEquals(listOf("dev"), lastSquad())
    }

    @Test
    fun aLeagueKeepsAPointsTable() = apiTest { client ->
        client.setUpProfile("asha")
        val teams = (1..3).map { client.team("asha", "Team $it") }
        val league = client.tournament("asha", CreateTournamentRequest("Sunday League", format = TournamentFormat.ROUND_ROBIN, oversPerInnings = 1))
        teams.forEach { client.enter("asha", league.tournament.id, it.id) }
        val started = client.post("/tournaments/${league.tournament.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>()
        assertEquals(3, started.fixtures.size)
        // Home lists the unscheduled matchdays in playing order, Matchday 1 first (#198).
        val upcoming = client.get("/feed") { bearerAuth("test-asha") }.body<TodayFeed>().upcoming
        assertEquals(listOf(1, 2, 3), upcoming.map { it.fixture!!.round })
        started.fixtures.forEach { client.playFixture(it, aWins = true) }

        val done = client.details(league.tournament.id)
        val table = done.tables.single()
        assertEquals(3, table.size)
        assertTrue(table.all { it.played == 2 })
        assertEquals(table.first().teamId, done.championId)
    }

    @Test
    fun teamAdminsRegisterAndOrganisersReview() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("dev", name = "Dev")
        val devs = client.team("dev", "Dev XI")
        val closed = client.tournament(
            "asha",
            CreateTournamentRequest("Closed Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 5, teamEntry = EntryPolicy.ORGANISERS),
        )
        assertEquals(HttpStatusCode.Forbidden, client.enter("dev", closed.tournament.id, devs.id).status)

        val open = client.tournament("asha", CreateTournamentRequest("Open Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 5, teamEntry = EntryPolicy.APPROVAL))
        val pending = client.enter("dev", open.tournament.id, devs.id).body<TournamentDetails>()
        assertEquals(EntryStatus.PENDING, pending.tournament.teams.single().status)
        assertEquals(listOf("Open Cup"), client.get("/tournaments/mine") { bearerAuth("test-dev") }.body<List<TournamentSummary>>().map { it.name })
        // Only organisers review entries or start the tournament.
        assertEquals(HttpStatusCode.Forbidden, client.post("/tournaments/${open.tournament.id}/start") { bearerAuth("test-dev") }.status)
        val reviewed = client.put("/tournaments/${open.tournament.id}/teams/${devs.id}") {
            bearerAuth("test-asha")
            jsonBody(ReviewEntryRequest(confirm = true))
        }.body<TournamentDetails>()
        assertEquals(EntryStatus.CONFIRMED, reviewed.tournament.teams.single().status)
        // Confirmed, the team's members make up its squad.
        assertEquals(listOf("dev"), reviewed.tournament.squad(devs.id).map { it.player.profileId })
        // Asha heard about the request, and Dev about the answer.
        assertEquals(listOf(NotificationKind.ENTRY_REQUEST), client.inbox("asha").map { it.kind })
        assertEquals(listOf(NotificationKind.ENTRY_CONFIRMED), client.inbox("dev").map { it.kind })
        assertEquals(open.tournament.id, client.inbox("dev").single().tournamentId)
        // One team isn't enough for a knockout.
        assertEquals(HttpStatusCode.Conflict, client.post("/tournaments/${open.tournament.id}/start") { bearerAuth("test-asha") }.status)
    }

    @Test
    fun reschedulingTellsFollowers() {
        val push = RecordingPushSender()
        apiTest(push) { client ->
            client.setUpProfile("asha")
            client.setUpProfile("dev", name = "Dev")
            val one = client.team("asha", "Team 1")
            val two = client.team("asha", "Team 2")
            client.put("/follows/team/${one.id}") { bearerAuth("test-dev") }
            // The organiser follows the team too, but isn't told about their own edits.
            client.put("/follows/team/${one.id}") { bearerAuth("test-asha") }
            listOf("dev", "asha").forEach { client.put("/me/push-token") { bearerAuth("test-$it"); jsonBody(PushTokenRequest("$it-phone")) } }
            val series = client.tournament("asha", CreateTournamentRequest("Series", format = TournamentFormat.BEST_OF_THREE, oversPerInnings = 5))
            client.enter("asha", series.tournament.id, one.id)
            client.enter("asha", series.tournament.id, two.id)
            val fixture = client.post("/tournaments/${series.tournament.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>().fixtures.single()
            suspend fun schedule(at: Long?) =
                client.put("/matches/${fixture.id}/schedule") { bearerAuth("test-asha"); jsonBody(ScheduleRequest(at)) }

            // Scheduling a fixture isn't "started".
            assertTrue(client.get("/notifications") { bearerAuth("test-dev") }.body<List<Notification>>().isEmpty())
            // 1_800_009_000_000 is Fri 15 Jan 2027, 4:00 pm in India. A first time is the schedule, not a change (#260).
            val moved = schedule(1_800_009_000_000)
            assertEquals(1_800_009_000_000, moved.body<MatchDetails>().match.scheduledAt)
            assertEquals(HttpStatusCode.Forbidden, client.put("/matches/${fixture.id}/schedule") { bearerAuth("test-dev"); jsonBody(ScheduleRequest(null)) }.status)
            assertEquals(listOf("Team 1 vs Team 2: Fri 15 Jan, 4:00 pm"), push.sent)
            schedule(1_800_012_600_000)
            schedule(null)
            assertEquals(
                listOf("Team 1 vs Team 2: Fri 15 Jan, 4:00 pm", "Team 1 vs Team 2 moved to Fri 15 Jan, 5:00 pm", "Team 1 vs Team 2 no longer has a start time"),
                push.sent,
            )
            assertEquals(setOf("dev-phone"), push.devices.toSet())
            val inbox = client.get("/notifications") { bearerAuth("test-dev") }.body<List<Notification>>()
            assertEquals(
                listOf(NotificationKind.FIXTURE_RESCHEDULED, NotificationKind.FIXTURE_RESCHEDULED, NotificationKind.FIXTURE_SCHEDULED),
                inbox.map { it.kind },
            )
            assertEquals(listOf("", "1800012600000", "1800009000000"), inbox.map { it.detail })
            assertTrue(client.get("/notifications") { bearerAuth("test-asha") }.body<List<Notification>>().none { it.matchId == fixture.id })
        }
    }

    @Test
    fun aNoShowIsAWalkoverAndUndoPutsTheFixtureBack() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("ravi", name = "Ravi", phone = "+91 98765 00000")
        val teams = (1..4).map { client.team("asha", "Team $it") }
        val cup = client.tournament("asha", CreateTournamentRequest("Final Day", format = TournamentFormat.KNOCKOUT, oversPerInnings = 1))
        teams.forEach { client.enter("asha", cup.tournament.id, it.id) }
        val semis = client.post("/tournaments/${cup.tournament.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>().fixtures
        // Team 1 doesn't turn up for its semi against Team 4.
        val final = semis[0]
        val walkover = EndBeforeStartRequest(MatchEnding.WALKOVER, winner = TeamSide.B)

        // Only an organiser can hand out a walkover.
        assertEquals(HttpStatusCode.Forbidden, client.post("/matches/${final.id}/end") { bearerAuth("test-ravi"); jsonBody(walkover) }.status)
        // A walkover needs the team that turned up.
        assertEquals(
            HttpStatusCode.BadRequest,
            client.post("/matches/${final.id}/end") { bearerAuth("test-asha"); jsonBody(EndBeforeStartRequest(MatchEnding.WALKOVER)) }.status,
        )

        val ended = client.post("/matches/${final.id}/end") { bearerAuth("test-asha"); jsonBody(walkover) }.body<MatchDetails>().match
        assertEquals(MatchStatus.COMPLETED, ended.status)
        assertEquals(MatchResult(TeamSide.B, ending = MatchEnding.WALKOVER), ended.result)
        assertTrue(ended.innings.isEmpty())
        assertEquals("Team 4 won by walkover", ended.scoreSummary)

        // Recorded by mistake: undo puts it back on the schedule, waiting for its toss.
        val reopened = client.delete("/matches/${final.id}/last") { bearerAuth("test-asha") }.body<MatchDetails>().match
        assertEquals(MatchStatus.SCHEDULED, reopened.status)
        assertNull(reopened.result)

        // Given again, the walkover sends Team 4 to the final.
        client.post("/matches/${final.id}/end") { bearerAuth("test-asha"); jsonBody(walkover) }
        client.playFixture(semis[1], aWins = true)
        val decider = client.details(cup.tournament.id).fixtures.single { it.fixture!!.stage == Stage.FINAL }
        assertEquals("Team 2" to "Team 4", decider.teamA.name to decider.teamB.name)
    }

    @Test
    fun reopeningAFinishedFixtureRemakesTheNextRound() = apiTest { client ->
        client.setUpProfile("asha")
        val teams = (1..4).map { client.team("asha", "Team $it") }
        val cup = client.tournament("asha", CreateTournamentRequest("Second Look Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 1))
        teams.forEach { client.enter("asha", cup.tournament.id, it.id) }
        val semis = client.post("/tournaments/${cup.tournament.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>().fixtures
        suspend fun walkover(fixture: Match, winner: TeamSide) =
            client.post("/matches/${fixture.id}/end") { bearerAuth("test-asha"); jsonBody(EndBeforeStartRequest(MatchEnding.WALKOVER, winner = winner)) }
        fun TournamentDetails.final() = fixtures.singleOrNull { it.fixture!!.stage == Stage.FINAL }

        walkover(semis[0], TeamSide.A)
        walkover(semis[1], TeamSide.A)
        assertEquals("Team 1" to "Team 2", client.details(cup.tournament.id).final()!!.let { it.teamA.name to it.teamB.name })

        val firstFinal = client.details(cup.tournament.id).final()!!
        client.put("/matches/${firstFinal.id}/schedule") { bearerAuth("test-asha"); jsonBody(ScheduleRequest(1_800_000_000_000)) }

        // The second semi's walkover went to the wrong team: putting it back leaves the final in place, but it
        // can't start until the semi is settled...
        assertEquals(HttpStatusCode.OK, client.delete("/matches/${semis[1].id}/last") { bearerAuth("test-asha") }.status)
        assertEquals(firstFinal.id, client.details(cup.tournament.id).final()!!.id)
        val early = client.post("/matches/${firstFinal.id}/end") { bearerAuth("test-asha"); jsonBody(EndBeforeStartRequest(MatchEnding.WALKOVER, winner = TeamSide.A)) }
        assertEquals(HttpStatusCode.Conflict, early.status)
        assertTrue(early.bodyAsText().contains(TournamentError.EARLIER_ROUND_REOPENED.message))
        // ...and giving it to the other team makes the final again, with them in it, at the time already set.
        walkover(semis[1], TeamSide.B)
        val final = client.details(cup.tournament.id).final()!!
        assertEquals("Team 1" to "Team 3", final.teamA.name to final.teamB.name)
        assertEquals(1_800_000_000_000, final.scheduledAt)

        // Once the final has started, the semis' results stand.
        client.playFixture(final, aWins = true)
        val refused = client.delete("/matches/${semis[1].id}/last") { bearerAuth("test-asha") }
        assertEquals(HttpStatusCode.Conflict, refused.status)
        assertTrue(refused.bodyAsText().contains(TournamentError.NEXT_ROUND_STARTED.message))
        assertEquals(teams[0].id, client.details(cup.tournament.id).championId)
    }

    @Test
    fun aCorrectionThatEndsTheSameWayLeavesTheNextRoundAlone() = apiTest { client ->
        client.setUpProfile("asha")
        val teams = (1..5).map { client.team("asha", "Team $it") }
        val cup = client.tournament("asha", CreateTournamentRequest("Typo Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 1))
        teams.forEach { client.enter("asha", cup.tournament.id, it.id) }
        // Five teams: seeds 1-3 have byes, 4 plays 5.
        val quarter = client.post("/tournaments/${cup.tournament.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>().fixtures.single()
        suspend fun walkover(winner: TeamSide) =
            client.post("/matches/${quarter.id}/end") { bearerAuth("test-asha"); jsonBody(EndBeforeStartRequest(MatchEnding.WALKOVER, winner = winner)) }
        suspend fun semis() = client.details(cup.tournament.id).fixtures.filter { it.fixture!!.stage == Stage.SEMIFINAL }.sortedBy { it.fixture!!.number }
        walkover(TeamSide.A)
        val before = semis()
        assertEquals(listOf("Team 1" to "Team 4", "Team 2" to "Team 3"), before.map { it.teamA.name to it.teamB.name })
        before.forEach { client.put("/matches/${it.id}/schedule") { bearerAuth("test-asha"); jsonBody(ScheduleRequest(1_800_000_000_000)) } }

        // Reopened and given the same way: both semis keep their IDs and times.
        client.delete("/matches/${quarter.id}/last") { bearerAuth("test-asha") }
        walkover(TeamSide.A)
        assertEquals(before.map { it.id to 1_800_000_000_000 }, semis().map { it.id to it.scheduledAt })

        // Given the other way: only the semi Team 4 was in changes, and keeps its slot's time.
        client.delete("/matches/${quarter.id}/last") { bearerAuth("test-asha") }
        walkover(TeamSide.B)
        val after = semis()
        assertEquals(listOf("Team 1" to "Team 5", "Team 2" to "Team 3"), after.map { it.teamA.name to it.teamB.name })
        assertEquals(before[1].id, after[1].id)
        assertTrue(after[0].id != before[0].id)
        assertTrue(after.all { it.scheduledAt == 1_800_000_000_000 })
    }

    @Test
    fun aReopenedFixtureHoldsUpOnlyTheFixturesItDecides() = apiTest { client ->
        client.setUpProfile("asha")
        val teams = (1..5).map { client.team("asha", "Team $it") }
        val cup = client.tournament("asha", CreateTournamentRequest("Byes Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 1))
        teams.forEach { client.enter("asha", cup.tournament.id, it.id) }
        // Five teams: seeds 1-3 have byes, 4 plays 5; the semis are 1 v (4 or 5) and 2 v 3.
        val quarter = client.post("/tournaments/${cup.tournament.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>().fixtures.single()
        suspend fun walkover(fixture: Match, winner: TeamSide) =
            client.post("/matches/${fixture.id}/end") { bearerAuth("test-asha"); jsonBody(EndBeforeStartRequest(MatchEnding.WALKOVER, winner = winner)) }
        suspend fun semis() = client.details(cup.tournament.id).fixtures.filter { it.fixture!!.stage == Stage.SEMIFINAL }.sortedBy { it.fixture!!.number }
        walkover(quarter, TeamSide.A)
        val (first, second) = semis()

        // #244: with the quarter-final reopened, Team 2 v Team 3 doesn't depend on it and can be played...
        client.delete("/matches/${quarter.id}/last") { bearerAuth("test-asha") }
        assertEquals(HttpStatusCode.OK, walkover(second, TeamSide.A).status)
        // ...but Team 1's semi waits, since the quarter-final decides who Team 1 plays.
        val early = walkover(first, TeamSide.A)
        assertEquals(HttpStatusCode.Conflict, early.status)
        assertTrue(early.bodyAsText().contains(TournamentError.EARLIER_ROUND_REOPENED.message))

        // Settled the other way: Team 1's semi is made again with Team 5; the finished one stands.
        walkover(quarter, TeamSide.B)
        val after = semis()
        assertEquals(listOf("Team 1" to "Team 5", "Team 2" to "Team 3"), after.map { it.teamA.name to it.teamB.name })
        assertEquals(second.id, after[1].id)
        assertEquals(MatchStatus.COMPLETED, after[1].status)
        walkover(after[0], TeamSide.A)
        val final = client.details(cup.tournament.id).fixtures.single { it.fixture!!.stage == Stage.FINAL }
        assertEquals("Team 1" to "Team 2", final.teamA.name to final.teamB.name)
    }

    @Test
    fun theRoundAfterIsMadeWhenAReopenedFixtureFinishesLast() = apiTest { client ->
        client.setUpProfile("asha")
        val teams = (1..2).map { client.team("asha", "Team $it") }
        val series = client.tournament("asha", CreateTournamentRequest("Decider Series", format = TournamentFormat.BEST_OF_THREE, oversPerInnings = 1))
        teams.forEach { client.enter("asha", series.tournament.id, it.id) }
        val game1 = client.post("/tournaments/${series.tournament.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>().fixtures.single()
        suspend fun walkover(fixture: Match, winner: TeamSide) =
            client.post("/matches/${fixture.id}/end") { bearerAuth("test-asha"); jsonBody(EndBeforeStartRequest(MatchEnding.WALKOVER, winner = winner)) }
        walkover(game1, TeamSide.A)
        val game2 = client.details(series.tournament.id).fixtures.single { it.id != game1.id }

        // Game 2 is the same two teams whatever game 1's result, so it goes ahead while game 1 is reopened.
        client.delete("/matches/${game1.id}/last") { bearerAuth("test-asha") }
        assertEquals(HttpStatusCode.OK, walkover(game2, TeamSide.B).status)
        assertEquals(2, client.details(series.tournament.id).fixtures.size)
        // Game 1 settled at one each: the decider is made.
        walkover(game1, TeamSide.A)
        assertEquals(3, client.details(series.tournament.id).fixtures.size)
    }

    @Test
    fun undoingTheLastBallAndEnteringItAgainKeepsTheNextRound() = apiTest { client ->
        client.setUpProfile("asha")
        val teams = (1..5).map { client.team("asha", "Team $it") }
        val cup = client.tournament("asha", CreateTournamentRequest("Typo Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 1))
        teams.forEach { client.enter("asha", cup.tournament.id, it.id) }
        val quarter = client.post("/tournaments/${cup.tournament.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>().fixtures.single()
        suspend fun semis() = client.details(cup.tournament.id).fixtures.filter { it.fixture!!.stage == Stage.SEMIFINAL }.sortedBy { it.fixture!!.number }
        client.playFixture(quarter, aWins = true)
        val before = semis()
        before.forEach { client.put("/matches/${it.id}/schedule") { bearerAuth("test-asha"); jsonBody(ScheduleRequest(1_800_000_000_000)) } }

        // The scorer undoes the winning ball (#202): the semis stay, but the one its winner is in can't start
        // until it's settled.
        val last = client.get("/matches/${quarter.id}") { bearerAuth("test-asha") }.body<MatchDetails>().deliveries.last()
        assertEquals(HttpStatusCode.OK, client.delete("/matches/${quarter.id}/last") { bearerAuth("test-asha") }.status)
        assertEquals(before.map { it.id }, semis().map { it.id })
        val squad = { team: Team -> SquadRequest(team.name, listOf(SquadPlayer("${team.name} 1"), SquadPlayer("${team.name} 2")), teamId = team.teamId) }
        val early = client.post("/matches/${before[0].id}/start") {
            bearerAuth("test-asha")
            jsonBody(StartFixtureRequest(squad(before[0].teamA), squad(before[0].teamB), TeamSide.A, TossDecision.BAT))
        }
        assertEquals(HttpStatusCode.Conflict, early.status)
        assertTrue(early.bodyAsText().contains(TournamentError.EARLIER_ROUND_REOPENED.message))

        // Entering the same ball again changes nothing.
        assertEquals(HttpStatusCode.OK, client.record("asha", quarter.id, last).status)
        assertEquals(before.map { it.id to 1_800_000_000_000 }, semis().map { it.id to it.scheduledAt })
    }

    @Test
    fun rainDuringALeagueMatchIsAPointEach() = apiTest { client ->
        client.setUpProfile("asha")
        val teams = (1..4).map { client.team("asha", "Team $it") }
        val league = client.tournament("asha", CreateTournamentRequest("Monsoon League", format = TournamentFormat.ROUND_ROBIN, oversPerInnings = 2))
        teams.forEach { client.enter("asha", league.tournament.id, it.id) }
        val fixture = client.post("/tournaments/${league.tournament.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>().fixtures.first()
        val squad = { side: TeamSide ->
            val team = fixture.team(side)
            SquadRequest(team.name, listOf(SquadPlayer("${team.name} 1"), SquadPlayer("${team.name} 2")), teamId = team.teamId)
        }
        val started = client.post("/matches/${fixture.id}/start") {
            bearerAuth("test-asha")
            jsonBody(StartFixtureRequest(squad(TeamSide.A), squad(TeamSide.B), TeamSide.A, TossDecision.BAT))
        }.body<MatchDetails>().match
        val (a1, a2) = started.teamA.players
        client.record("asha", started.id, Delivery(0, 1, a1.id, a2.id, started.teamB.players[0].id, runsOffBat = 4))

        val rain: MatchEvent = MatchEvent.EndMatch(1, 1, MatchEnding.ABANDONED, reason = AbandonReason.RAIN)
        val after = client.post("/matches/${started.id}/events") {
            bearerAuth("test-asha")
            contentType(ContentType.Application.Json)
            setBody(rain)
        }.body<MatchDetails>()
        assertEquals(MatchStatus.COMPLETED, after.match.status)
        assertTrue(after.match.result!!.isNoResult)
        assertTrue(after.match.scoreSummary.endsWith("No result (rain)"))
        // Nothing more can be scored once it's over.
        assertEquals(HttpStatusCode.Conflict, client.record("asha", started.id, Delivery(2, 1, a1.id, a2.id, started.teamB.players[0].id)).status)

        val table = client.details(league.tournament.id).tables.single()
        val rained = table.filter { it.teamId == fixture.teamA.teamId || it.teamId == fixture.teamB.teamId }
        assertTrue(rained.all { it.points == 1 && it.played == 1 && it.noResult == 1 && it.ballsFaced == 0 })
    }

    @Test
    fun organisersChangeWhoCanEnterUntilTheStart() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("dev", name = "Dev")
        val teams = (1..2).map { client.team("asha", "Team $it") }
        val devs = client.team("dev", "Dev XI")
        val cup = client.tournament(
            "asha",
            CreateTournamentRequest("Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 5, teamEntry = EntryPolicy.ORGANISERS, playerEntry = EntryPolicy.ORGANISERS),
        ).tournament
        assertEquals(HttpStatusCode.Forbidden, client.addPlayer("dev", cup.id).status)
        val settings = EntrySettingsRequest(teamEntry = EntryPolicy.OPEN, playerEntry = EntryPolicy.APPROVAL)
        assertEquals(HttpStatusCode.Forbidden, client.put("/tournaments/${cup.id}/entry") { bearerAuth("test-dev"); jsonBody(settings) }.status)
        val opened = client.put("/tournaments/${cup.id}/entry") { bearerAuth("test-asha"); jsonBody(settings) }.body<TournamentDetails>().tournament
        assertEquals(EntryPolicy.OPEN to EntryPolicy.APPROVAL, opened.teamEntry to opened.playerEntry)
        assertTrue(client.get("/t/${cup.id}").bodyAsText().contains("taking teams and players"))

        // Open entry: Dev's team is in straight away, and Asha hears it joined.
        val joined = client.enter("dev", cup.id, devs.id).body<TournamentDetails>().tournament
        assertEquals(EntryStatus.CONFIRMED, joined.teams.single().status)
        assertEquals(listOf(NotificationKind.ENTRY_JOINED), client.inbox("asha").map { it.kind })

        teams.forEach { client.enter("asha", cup.id, it.id) }
        client.post("/tournaments/${cup.id}/start") { bearerAuth("test-asha") }
        assertEquals(HttpStatusCode.Conflict, client.put("/tournaments/${cup.id}/entry") { bearerAuth("test-asha"); jsonBody(settings) }.status)
    }

    @Test
    fun playersJoinThePoolAndOrganisersPlaceThem() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("dev", name = "Dev")
        client.setUpProfile("kabir", name = "Kabir")
        client.setUpProfile("ravi", name = "Ravi")
        val strikers = client.team("asha", "Strikers")
        val royals = client.team("ravi", "Royals")
        val cup = client.tournament("asha", CreateTournamentRequest("Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 5, playerEntry = EntryPolicy.APPROVAL)).tournament
        client.enter("asha", cup.id, strikers.id)
        client.enter("asha", cup.id, royals.id)

        // Dev asks to join; Asha hears, and puts him in the Strikers' squad.
        val asked = client.addPlayer("dev", cup.id).body<TournamentDetails>().tournament
        assertEquals(EntryStatus.PENDING, asked.entryOf("dev")!!.status)
        assertEquals(HttpStatusCode.Conflict, client.addPlayer("dev", cup.id).status)
        assertEquals(NotificationKind.ENTRY_REQUEST, client.inbox("asha").first().kind)
        assertEquals(HttpStatusCode.Forbidden, client.place("dev", cup.id, "dev", strikers.id).status)
        val placed = client.place("asha", cup.id, "dev", strikers.id).body<TournamentDetails>().tournament
        assertEquals(listOf("asha", "dev"), placed.squad(strikers.id).map { it.player.profileId })
        assertEquals(listOf(NotificationKind.SQUAD_PLACED), client.inbox("dev").map { it.kind })
        assertEquals("Strikers", client.inbox("dev").single().playerName)

        // One squad per tournament: Ravi can't put Dev in the Royals too, and can only add his own members.
        client.post("/teams/${royals.id}/members") { bearerAuth("test-ravi"); jsonBody(AddMemberRequest(profileId = "dev")) }
        val twice = client.addPlayer("ravi", cup.id, AddTournamentPlayerRequest("dev", royals.id))
        assertEquals(HttpStatusCode.Conflict, twice.status)
        assertTrue(twice.bodyAsText().contains("Strikers"))
        assertEquals(HttpStatusCode.Forbidden, client.addPlayer("ravi", cup.id, AddTournamentPlayerRequest("kabir", royals.id)).status)

        // Kabir joins and is turned down; the Strikers leaving sends Dev back to the pool, and Asha with them.
        client.addPlayer("kabir", cup.id)
        client.delete("/tournaments/${cup.id}/players/kabir") { bearerAuth("test-asha") }
        assertEquals(listOf(NotificationKind.ENTRY_REJECTED), client.inbox("kabir").map { it.kind })
        val left = client.delete("/tournaments/${cup.id}/teams/${strikers.id}") { bearerAuth("test-asha") }.body<TournamentDetails>().tournament
        assertEquals(listOf("dev"), left.pool.map { it.player.profileId })
        assertNull(left.entryOf("asha"))
        assertNull(left.entryOf("kabir"))
        // Dev's tournaments now include the cup, as a player.
        assertEquals(listOf("Cup"), client.get("/tournaments/mine") { bearerAuth("test-dev") }.body<List<TournamentSummary>>().map { it.name })
    }

    @Test
    fun fixturesOnlyFieldSquadPlayers() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("dev", name = "Dev")
        client.setUpProfile("kabir", name = "Kabir")
        val one = client.team("asha", "Team 1")
        val two = client.team("dev", "Team 2")
        client.post("/teams/${two.id}/members") { bearerAuth("test-dev"); jsonBody(AddMemberRequest(profileId = "kabir")) }
        val series = client.tournament("asha", CreateTournamentRequest("Series", format = TournamentFormat.BEST_OF_THREE, oversPerInnings = 5)).tournament
        client.enter("asha", series.id, one.id)
        client.enter("asha", series.id, two.id)
        // Kabir waits in the pool and never gets a squad; it's dropped when the series starts if still waiting.
        client.delete("/tournaments/${series.id}/players/kabir") { bearerAuth("test-dev") }
        client.addPlayer("kabir", series.id)
        val fixture = client.post("/tournaments/${series.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>().fixtures.single()
        assertNull(client.details(series.id).tournament.entryOf("kabir"))

        fun start(b: List<SquadPlayer>) = StartFixtureRequest(
            SquadRequest("Team 1", listOf(SquadPlayer("Asha", "asha"), SquadPlayer("Guest")), teamId = one.id),
            SquadRequest("Team 2", b, teamId = two.id),
            TeamSide.A,
            TossDecision.BAT,
        )
        val outsider = client.post("/matches/${fixture.id}/start") { bearerAuth("test-asha"); jsonBody(start(listOf(SquadPlayer("Dev", "dev"), SquadPlayer("Kabir", "kabir")))) }
        assertEquals(HttpStatusCode.BadRequest, outsider.status)
        assertTrue(outsider.bodyAsText().contains("Kabir"))
        // Guests can stand in.
        val started = client.post("/matches/${fixture.id}/start") { bearerAuth("test-asha"); jsonBody(start(listOf(SquadPlayer("Dev", "dev"), SquadPlayer("Guest 2")))) }
        assertEquals(HttpStatusCode.OK, started.status)
    }

    @Test
    fun organisersInviteAndEntrantsAcceptOrWithdraw() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("dev", name = "Dev")
        client.setUpProfile("kabir", name = "Kabir")
        val devs = client.team("dev", "Dev XI")
        val others = (1..2).map { client.team("asha", "Team $it") }
        val cup = client.tournament("asha", CreateTournamentRequest("Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 5)).tournament
        suspend fun invite(teamId: String) = client.post("/tournaments/${cup.id}/teams") { bearerAuth("test-asha"); jsonBody(EnterTeamRequest(teamId, invite = true)) }

        // Asha invites Dev XI; only its admin can accept, and then it's in with its squad.
        assertEquals(EntryStatus.INVITED, invite(devs.id).body<TournamentDetails>().tournament.teams.single().status)
        assertEquals(listOf(NotificationKind.ENTRY_INVITED), client.inbox("dev").map { it.kind })
        assertEquals(HttpStatusCode.Forbidden, client.post("/tournaments/${cup.id}/teams/${devs.id}/accept") { bearerAuth("test-kabir") }.status)
        val accepted = client.post("/tournaments/${cup.id}/teams/${devs.id}/accept") { bearerAuth("test-dev") }.body<TournamentDetails>().tournament
        assertEquals(EntryStatus.CONFIRMED, accepted.teams.single().status)
        assertEquals(listOf("dev"), accepted.squad(devs.id).map { it.player.profileId })
        assertEquals(listOf(NotificationKind.ENTRY_JOINED), client.inbox("asha").map { it.kind })

        // Only organisers invite; Kabir accepts his own invite, then leaves.
        assertEquals(HttpStatusCode.Forbidden, client.addPlayer("dev", cup.id, AddTournamentPlayerRequest("kabir", invite = true)).status)
        client.addPlayer("asha", cup.id, AddTournamentPlayerRequest("kabir", invite = true))
        assertEquals(listOf(NotificationKind.ENTRY_INVITED), client.inbox("kabir").map { it.kind })
        assertEquals(HttpStatusCode.Forbidden, client.post("/tournaments/${cup.id}/players/kabir/accept") { bearerAuth("test-dev") }.status)
        val kabir = client.post("/tournaments/${cup.id}/players/kabir/accept") { bearerAuth("test-kabir") }.body<TournamentDetails>().tournament.entryOf("kabir")
        assertEquals(EntryStatus.CONFIRMED, kabir?.status)
        client.delete("/tournaments/${cup.id}/players/kabir") { bearerAuth("test-kabir") }

        // Dev withdraws his team; Asha hears both.
        assertEquals(HttpStatusCode.Forbidden, client.delete("/tournaments/${cup.id}/teams/${devs.id}") { bearerAuth("test-kabir") }.status)
        val withdrawn = client.delete("/tournaments/${cup.id}/teams/${devs.id}") { bearerAuth("test-dev") }.body<TournamentDetails>().tournament
        assertTrue(withdrawn.teams.isEmpty())
        assertEquals(listOf(NotificationKind.ENTRY_WITHDRAWN, NotificationKind.ENTRY_WITHDRAWN), client.inbox("asha").take(2).map { it.kind })

        // An invite nobody accepts doesn't play.
        invite(devs.id)
        others.forEach { client.enter("asha", cup.id, it.id) }
        val started = client.post("/tournaments/${cup.id}/start") { bearerAuth("test-asha") }.body<TournamentDetails>().tournament
        assertEquals(listOf("Team 1", "Team 2"), started.teams.map { it.name })
    }

    @Test
    fun fullTournamentsKeepAWaitingListAndEntriesClose() = apiTest { client ->
        for ((uid, name) in listOf("asha" to "Asha", "dev" to "Dev", "kabir" to "Kabir", "ravi" to "Ravi", "neel" to "Neel", "isha" to "Isha", "om" to "Om")) {
            client.setUpProfile(uid, name = name)
        }
        val devs = client.team("dev", "Dev XI")
        val kabirs = client.team("kabir", "Kabir XI")
        val ravis = client.team("ravi", "Ravi XI")
        val cup = client.tournament(
            "asha",
            CreateTournamentRequest(
                "Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 5,
                teamEntry = EntryPolicy.OPEN, playerEntry = EntryPolicy.APPROVAL, maxTeams = 2, maxPlayers = 1,
            ),
        ).tournament
        client.enter("dev", cup.id, devs.id)
        client.enter("kabir", cup.id, kabirs.id)
        val full = client.enter("ravi", cup.id, ravis.id).body<TournamentDetails>().tournament
        assertEquals(EntryStatus.WAITLISTED, full.teams.single { it.teamId == ravis.id }.status)

        // Dev withdraws, so Ravi's team moves up and, entry being open, is straight in.
        val moved = client.delete("/tournaments/${cup.id}/teams/${devs.id}") { bearerAuth("test-dev") }.body<TournamentDetails>().tournament
        assertEquals(EntryStatus.CONFIRMED, moved.teams.single { it.teamId == ravis.id }.status)
        assertEquals(listOf("ravi"), moved.squad(ravis.id).map { it.player.profileId })
        assertEquals(listOf(NotificationKind.ENTRY_CONFIRMED), client.inbox("ravi").map { it.kind })

        // One player place: Neel's request takes it and Isha waits; turning Neel down moves her up to be confirmed.
        client.addPlayer("neel", cup.id)
        assertEquals(EntryStatus.WAITLISTED, client.addPlayer("isha", cup.id).body<TournamentDetails>().tournament.entryOf("isha")!!.status)
        val next = client.delete("/tournaments/${cup.id}/players/neel") { bearerAuth("test-asha") }.body<TournamentDetails>().tournament
        assertEquals(EntryStatus.PENDING, next.entryOf("isha")!!.status)
        assertEquals(listOf(NotificationKind.ENTRY_PROMOTED), client.inbox("isha").map { it.kind })
        assertEquals(NotificationKind.ENTRY_REQUEST, client.inbox("asha").first().kind)

        // Raising the limit lets the next one in; closing entry stops anyone new asking.
        val invalid = EntrySettingsRequest(EntryPolicy.OPEN, EntryPolicy.APPROVAL, maxTeams = 1)
        assertEquals(HttpStatusCode.BadRequest, client.put("/tournaments/${cup.id}/entry") { bearerAuth("test-asha"); jsonBody(invalid) }.status)
        val closed = EntrySettingsRequest(EntryPolicy.OPEN, EntryPolicy.APPROVAL, maxTeams = 2, maxPlayers = 1, entryClosesAt = 1)
        client.put("/tournaments/${cup.id}/entry") { bearerAuth("test-asha"); jsonBody(closed) }
        assertEquals(HttpStatusCode.Conflict, client.addPlayer("om", cup.id).status)
    }

    @Test
    fun tournamentsOpenToJoinAreListedByCitySoonestFirst() = apiTest { client ->
        client.setUpProfile("asha")
        fun request(name: String, city: String, startsAt: Long? = null, teams: EntryPolicy = EntryPolicy.APPROVAL, players: EntryPolicy = EntryPolicy.APPROVAL, closes: Long? = null) =
            CreateTournamentRequest(name, city, TournamentFormat.KNOCKOUT, 5, startsAt = startsAt, teamEntry = teams, playerEntry = players, entryClosesAt = closes)
        client.tournament("asha", request("Later Cup", "Pune", startsAt = 2_000_000_000_000))
        client.tournament("asha", request("Soon Cup", "pune", startsAt = 1_900_000_000_000, teams = EntryPolicy.ORGANISERS))
        client.tournament("asha", request("Undated Cup", "Pune"))
        client.tournament("asha", request("Invite Only", "Pune", teams = EntryPolicy.ORGANISERS, players = EntryPolicy.ORGANISERS))
        client.tournament("asha", request("Closed Cup", "Pune", closes = 1))
        client.tournament("asha", request("Mumbai Cup", "Mumbai"))
        val started = client.tournament("asha", request("Started Cup", "Pune", teams = EntryPolicy.ORGANISERS)).tournament
        (1..2).map { client.team("asha", "Team $it") }.forEach { client.enter("asha", started.id, it.id) }
        client.post("/tournaments/${started.id}/start") { bearerAuth("test-asha") }

        val pune = client.get("/tournaments/open?city=PUNE") { bearerAuth("test-asha") }.body<List<TournamentSummary>>()
        assertEquals(listOf("Soon Cup", "Later Cup", "Undated Cup"), pune.map { it.name })
        assertEquals(false to true, pune.first().takesTeams to pune.first().takesPlayers)
        assertEquals(4, client.get("/tournaments/open") { bearerAuth("test-asha") }.body<List<TournamentSummary>>().size)
    }

    @Test
    fun claimingAPlaceholderBringsItsTournamentPlacesAndOffers() = apiTest { client ->
        for ((uid, name) in listOf("asha" to "Asha", "dev" to "Dev")) client.setUpProfile(uid, name = name)
        val strikers = client.team("asha", "Strikers")
        val kabir = client.post("/teams/${strikers.id}/members") {
            bearerAuth("test-asha")
            jsonBody(AddMemberRequest(placeholderName = "Kabir"))
        }.body<SavedTeam>().members.single { it.player.isPlaceholder }
        val zoya = client.post("/players/placeholder") {
            bearerAuth("test-asha")
            jsonBody(AddMemberRequest(placeholderName = "Zoya", placeholderPhone = "9000022222"))
        }.body<PlayerSummary>()
        val devs = client.team("dev", "Dev XI")
        val cup = client.tournament(
            "asha",
            CreateTournamentRequest("Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 5, playerEntry = EntryPolicy.OPEN, poolMode = PoolMode.TEAMS),
        ).tournament
        client.enter("asha", cup.id, strikers.id)
        client.enter("asha", cup.id, devs.id)
        // Kabir is in the Strikers' squad; Zoya waits in the pool with an offer from Dev XI.
        assertEquals(strikers.id, client.details(cup.id).tournament.entryOf(kabir.player.profileId)!!.teamId)
        client.addPlayer("asha", cup.id, AddTournamentPlayerRequest(profileId = zoya.profileId))
        client.post("/tournaments/${cup.id}/players/${zoya.profileId}/offers") { bearerAuth("test-dev"); jsonBody(SquadOfferRequest(devs.id)) }

        client.setUpProfile("kabir", name = "Kabir")
        val claimedKabir = client.post("/players/claim") { bearerAuth("test-kabir"); jsonBody(ClaimRequest(code = kabir.claimCode)) }
        assertEquals(HttpStatusCode.OK, claimedKabir.status)
        client.setUpProfile("zoya", name = "Zoya", phone = "9000022222")
        val claimedZoya = client.post("/players/claim") { bearerAuth("test-zoya.919000022222"); jsonBody(ClaimRequest(profileId = zoya.profileId)) }
        assertEquals(HttpStatusCode.OK, claimedZoya.status)

        val after = client.details(cup.id).tournament
        assertEquals(strikers.id, after.entryOf("kabir")!!.teamId)
        assertNull(after.entryOf(kabir.player.profileId))
        assertNotNull(after.entryOf("zoya"))
        assertEquals(listOf(SquadOffer("zoya", devs.id)), after.offers)
    }

    @Test
    fun teamsAskPoolPlayersAndPlayersTakeOneOffer() = apiTest { client ->
        for ((uid, name) in listOf("asha" to "Asha", "dev" to "Dev", "ravi" to "Ravi", "kabir" to "Kabir")) client.setUpProfile(uid, name = name)
        val devs = client.team("dev", "Dev XI")
        val ravis = client.team("ravi", "Ravi XI")
        val cup = client.tournament(
            "asha",
            CreateTournamentRequest("Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 5, playerEntry = EntryPolicy.OPEN, poolMode = PoolMode.TEAMS),
        ).tournament
        client.enter("asha", cup.id, devs.id)
        client.enter("asha", cup.id, ravis.id)
        client.addPlayer("kabir", cup.id)
        suspend fun ask(uid: String, teamId: String) =
            client.post("/tournaments/${cup.id}/players/kabir/offers") { bearerAuth("test-$uid"); jsonBody(SquadOfferRequest(teamId)) }

        assertEquals(HttpStatusCode.OK, ask("dev", devs.id).status)
        assertEquals(HttpStatusCode.Conflict, ask("dev", devs.id).status)
        assertEquals(HttpStatusCode.Forbidden, ask("kabir", ravis.id).status)
        val asked = ask("ravi", ravis.id).body<TournamentDetails>().tournament
        assertEquals(listOf(devs.id, ravis.id), asked.offers.map { it.teamId })
        assertEquals(listOf(NotificationKind.SQUAD_OFFER, NotificationKind.SQUAD_OFFER), client.inbox("kabir").map { it.kind })

        // Kabir takes Dev's offer: he's in that squad, Ravi's offer goes, and Dev hears.
        assertEquals(HttpStatusCode.Forbidden, client.post("/tournaments/${cup.id}/players/kabir/offers/${devs.id}/accept") { bearerAuth("test-dev") }.status)
        val taken = client.post("/tournaments/${cup.id}/players/kabir/offers/${devs.id}/accept") { bearerAuth("test-kabir") }.body<TournamentDetails>().tournament
        assertEquals(devs.id, taken.entryOf("kabir")!!.teamId)
        assertTrue(taken.offers.isEmpty())
        assertEquals(NotificationKind.SQUAD_JOINED, client.inbox("dev").first().kind)

        // Where organisers pick, teams can't ask.
        client.put("/tournaments/${cup.id}/entry") { bearerAuth("test-asha"); jsonBody(EntrySettingsRequest(EntryPolicy.APPROVAL, EntryPolicy.OPEN)) }
        client.place("asha", cup.id, "kabir", null)
        assertEquals(HttpStatusCode.Conflict, ask("ravi", ravis.id).status)
    }

    @Test
    fun organisersMakePickupTeamsFromThePool() = apiTest { client ->
        val people = listOf("dev", "kabir", "ravi", "neel")
        client.setUpProfile("asha")
        people.forEach { client.setUpProfile(it, name = it.replaceFirstChar(Char::uppercase)) }
        val cup = client.tournament("asha", CreateTournamentRequest("Sunday Pickup", format = TournamentFormat.ROUND_ROBIN, oversPerInnings = 5, playerEntry = EntryPolicy.OPEN)).tournament
        people.forEach { client.addPlayer(it, cup.id) }
        suspend fun pickup(uid: String, request: PickupTeamsRequest) = client.post("/tournaments/${cup.id}/pickup") { bearerAuth("test-$uid"); jsonBody(request) }

        assertEquals(HttpStatusCode.Forbidden, pickup("dev", PickupTeamsRequest(listOf("Reds", "Blues"))).status)
        assertEquals(HttpStatusCode.BadRequest, pickup("asha", PickupTeamsRequest(listOf("Reds", "reds"))).status)
        val made = pickup("asha", PickupTeamsRequest(listOf("Reds", "Blues"))).body<TournamentDetails>().tournament
        assertEquals(listOf("Reds", "Blues"), made.confirmedTeams.map { it.name })
        assertTrue(made.pool.isEmpty())
        assertEquals(listOf(2, 2), made.confirmedTeams.map { made.squad(it.teamId).size })
        assertEquals(listOf(NotificationKind.SQUAD_PLACED), client.inbox("dev").map { it.kind })
    }

    @Test
    fun squadChangesAfterTheStartAreRecorded() = apiTest { client ->
        for ((uid, name) in listOf("asha" to "Asha", "dev" to "Dev", "kabir" to "Kabir")) client.setUpProfile(uid, name = name)
        val one = client.team("asha", "Team 1")
        val two = client.team("dev", "Team 2")
        val series = client.tournament("asha", CreateTournamentRequest("Series", format = TournamentFormat.BEST_OF_THREE, oversPerInnings = 5)).tournament
        client.enter("asha", series.id, one.id)
        client.enter("asha", series.id, two.id)
        // Before the start, changes aren't history.
        client.addPlayer("asha", series.id, AddTournamentPlayerRequest("kabir", two.id))
        client.delete("/tournaments/${series.id}/players/kabir") { bearerAuth("test-asha") }
        client.post("/tournaments/${series.id}/start") { bearerAuth("test-asha") }

        // Dev can't change his squad now; Asha brings Kabir in for Dev.
        assertEquals(HttpStatusCode.Conflict, client.addPlayer("dev", series.id, AddTournamentPlayerRequest("dev", two.id)).status)
        client.addPlayer("asha", series.id, AddTournamentPlayerRequest("kabir", two.id))
        val changed = client.delete("/tournaments/${series.id}/players/dev") { bearerAuth("test-asha") }.body<TournamentDetails>().tournament
        assertEquals(listOf("Kabir" to true, "Dev" to false), changed.squadChanges.map { it.name to it.added })
        assertTrue(changed.squadChanges.all { it.teamId == two.id })
    }

    @Test
    fun organisersAreRemindedOnceBeforeEntryCloses() = apiTest(entryReminderEveryMillis = 100) { client ->
        client.setUpProfile("asha")
        client.setUpProfile("dev", name = "Dev")
        val devs = client.team("dev", "Dev XI")
        val now = System.currentTimeMillis()
        val soon = client.tournament("asha", CreateTournamentRequest("Soon Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 5, entryClosesAt = now + 3_600_000)).tournament
        val later = client.tournament("asha", CreateTournamentRequest("Later Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 5, entryClosesAt = now + 3 * 86_400_000L)).tournament
        client.enter("dev", soon.id, devs.id)
        client.enter("dev", later.id, devs.id)

        var closing = emptyList<Notification>()
        var tries = 0
        while (closing.isEmpty() && tries++ < 50) {
            kotlinx.coroutines.delay(100)
            closing = client.inbox("asha").filter { it.kind == NotificationKind.ENTRY_CLOSING }
        }
        assertEquals(listOf(soon.id to 1), closing.map { it.tournamentId to it.value })
        // Once, not every time the check runs.
        kotlinx.coroutines.delay(400)
        assertEquals(1, client.inbox("asha").count { it.kind == NotificationKind.ENTRY_CLOSING })
    }
}
