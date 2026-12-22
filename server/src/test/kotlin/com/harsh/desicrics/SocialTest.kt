package com.harsh.desicrics

import com.harsh.desicrics.api.MatchDetails
import com.harsh.desicrics.api.PushTokenRequest
import com.harsh.desicrics.api.SquadPlayer
import com.harsh.desicrics.api.SquadRequest
import com.harsh.desicrics.api.TeamRequest
import com.harsh.desicrics.model.Delivery
import com.harsh.desicrics.model.Follow
import com.harsh.desicrics.model.FollowType
import com.harsh.desicrics.model.Notification
import com.harsh.desicrics.model.NotificationKind
import com.harsh.desicrics.model.PlayerPage
import com.harsh.desicrics.model.SavedTeam
import com.harsh.desicrics.model.SearchResults
import com.harsh.desicrics.model.MatchStatus
import com.harsh.desicrics.model.TodayFeed
import com.harsh.desicrics.model.Wicket
import com.harsh.desicrics.model.DismissalKind
import io.ktor.client.call.body
import io.ktor.client.plugins.websocket.receiveDeserialized
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SocialTest {

    @Test
    fun deletingAnAccountStopsItsFollowsInboxAndPushes() {
        val push = RecordingPushSender()
        apiTest(push) { client ->
            client.setUpProfile("asha")
            client.setUpProfile("dev", name = "Dev")
            val team = client.post("/teams") { bearerAuth("test-asha"); jsonBody(TeamRequest("Strikers")) }.body<SavedTeam>()
            client.put("/follows/team/${team.id}") { bearerAuth("test-dev") }
            client.put("/me/push-token") { bearerAuth("test-dev"); jsonBody(PushTokenRequest("device-1")) }
            val strikers = SquadRequest("Strikers", listOf(SquadPlayer("Asha", "asha"), SquadPlayer("Bilal")), teamId = team.id)

            suspend fun startMatch() {
                val match = client.createMatch("asha", overs = 20, teamA = strikers).match
                val (a1, a2) = match.teamA.players
                client.record("asha", match.id, Delivery(0, 1, a1.id, a2.id, match.teamB.players.first().id, runsOffBat = 1))
            }
            startMatch()
            assertEquals(listOf("device-1"), push.devices)
            assertEquals(1, client.get("/notifications") { bearerAuth("test-dev") }.body<List<Notification>>().size)

            assertEquals(HttpStatusCode.NoContent, client.delete("/me") { bearerAuth("test-dev") }.status)
            startMatch()
            assertEquals(listOf("device-1"), push.devices, "The deleted account's phone was still sent a notification")

            // Signing up again on the same login starts empty.
            client.setUpProfile("dev", name = "Dev")
            assertTrue(client.get("/follows") { bearerAuth("test-dev") }.body<List<Follow>>().isEmpty())
            assertTrue(client.get("/notifications") { bearerAuth("test-dev") }.body<List<Notification>>().isEmpty())
        }
    }

    @Test
    fun signingOutStopsThePhonesPushes() {
        val push = RecordingPushSender()
        apiTest(push) { client ->
            client.setUpProfile("asha")
            client.setUpProfile("dev", name = "Dev")
            val team = client.post("/teams") { bearerAuth("test-asha"); jsonBody(TeamRequest("Strikers")) }.body<SavedTeam>()
            client.put("/follows/team/${team.id}") { bearerAuth("test-dev") }
            client.put("/me/push-token") { bearerAuth("test-dev"); jsonBody(PushTokenRequest("device-1")) }
            client.put("/me/push-token") { bearerAuth("test-dev"); jsonBody(PushTokenRequest("device-2")) }

            // Someone else can't take a token off another account.
            client.delete("/me/push-token") { bearerAuth("test-asha"); jsonBody(PushTokenRequest("device-2")) }
            val signedOut = client.delete("/me/push-token") { bearerAuth("test-dev"); jsonBody(PushTokenRequest("device-1")) }
            assertEquals(HttpStatusCode.NoContent, signedOut.status)

            val strikers = SquadRequest("Strikers", listOf(SquadPlayer("Asha", "asha"), SquadPlayer("Bilal")), teamId = team.id)
            val match = client.createMatch("asha", overs = 20, teamA = strikers).match
            val (a1, a2) = match.teamA.players
            client.record("asha", match.id, Delivery(0, 1, a1.id, a2.id, match.teamB.players.first().id, runsOffBat = 1))
            // The inbox still fills; only the signed-out phone is left out.
            assertEquals(listOf("device-2"), push.devices)
        }
    }

    @Test
    fun followersHearAboutStartsResultsAndMilestones() {
        val push = RecordingPushSender()
        apiTest(push) { client ->
            client.setUpProfile("asha")
            client.setUpProfile("dev", name = "Dev")
            val team = client.post("/teams") { bearerAuth("test-asha"); jsonBody(TeamRequest("Strikers")) }.body<SavedTeam>()
            client.put("/follows/team/${team.id}") { bearerAuth("test-dev") }
            client.put("/follows/player/asha") { bearerAuth("test-dev") }
            client.put("/me/push-token") { bearerAuth("test-dev"); jsonBody(PushTokenRequest("device-1")) }

            val strikers = SquadRequest("Strikers", listOf(SquadPlayer("Asha", "asha"), SquadPlayer("Bilal")), teamId = team.id)
            val match = client.createMatch("asha", overs = 20, teamA = strikers).match
            val (a1, a2) = match.teamA.players
            val (b1, b2) = match.teamB.players

            suspend fun ball(seq: Int, striker: String, nonStriker: String, bowler: String, runs: Int = 0, wicket: Wicket? = null, innings: Int = 1) =
                assertEquals(HttpStatusCode.OK, client.record("asha", match.id, Delivery(seq, innings, striker, nonStriker, bowler, runs, wicket = wicket)).status)
            // Asha hits six sixes, Bilal gives her the strike back, and three more take her past 50: one milestone.
            repeat(6) { ball(it, a1.id, a2.id, b1.id, runs = 6) }
            ball(6, a2.id, a1.id, b2.id, runs = 1)
            repeat(3) { ball(7 + it, a1.id, a2.id, b2.id, runs = 6) }
            ball(10, a1.id, a2.id, b2.id, wicket = Wicket(DismissalKind.BOWLED, a1.id))
            // Royals need 56; they're bowled out first ball.
            ball(11, b1.id, b2.id, a1.id, wicket = Wicket(DismissalKind.BOWLED, b1.id), innings = 2)

            val inbox = client.get("/notifications") { bearerAuth("test-dev") }.body<List<Notification>>()
            assertEquals(
                listOf(NotificationKind.MATCH_RESULT, NotificationKind.MILESTONE_RUNS, NotificationKind.MATCH_STARTED),
                inbox.map { it.kind },
            )
            assertEquals(50, inbox[1].value)
            // The result says who won, then the scores (#218).
            assertEquals("Strikers won by 55 runs · Strikers 55/1 (1.5) · Royals 0/1 (0.1)", inbox[0].detail)
            assertEquals(3, push.sent.size)
            assertEquals("Strikers vs Royals: Strikers won by 55 runs · Strikers 55/1 (1.5) · Royals 0/1 (0.1)", push.sent.last())
            // Live score updates: end of over 1, then Asha's wicket ends the innings and Royals' ends the match.
            assertEquals(listOf("live", "live", "live_ended"), push.data.map { it.getValue("type") })
            assertEquals("Strikers 36/0 (1.0)", push.data.first().getValue("score"))
            // The scorer isn't told about their own match.
            assertTrue(client.get("/notifications") { bearerAuth("test-asha") }.body<List<Notification>>().isEmpty())

            assertEquals(3, client.get("/feed") { bearerAuth("test-dev") }.body<TodayFeed>().unreadNotifications)
            client.post("/notifications/read") { bearerAuth("test-dev") }
            assertEquals(0, client.get("/feed") { bearerAuth("test-dev") }.body<TodayFeed>().unreadNotifications)
        }
    }

    @Test
    fun undoingAndScoringAgainDoesNotRepeatAMilestoneOrResult() {
        val push = RecordingPushSender()
        apiTest(push) { client ->
            client.setUpProfile("asha")
            client.setUpProfile("dev", name = "Dev")
            client.put("/follows/player/asha") { bearerAuth("test-dev") }
            client.put("/me/push-token") { bearerAuth("test-dev"); jsonBody(PushTokenRequest("device-1")) }
            val match = client.createMatch("asha", overs = 20, teamA = SquadRequest("Strikers", listOf(SquadPlayer("Asha", "asha"), SquadPlayer("Bilal")))).match
            val (a1, a2) = match.teamA.players
            val (b1, b2) = match.teamB.players

            suspend fun ball(seq: Int, striker: String, nonStriker: String, bowler: String, runs: Int = 0, wicket: Wicket? = null, innings: Int = 1) =
                assertEquals(HttpStatusCode.OK, client.record("asha", match.id, Delivery(seq, innings, striker, nonStriker, bowler, runs, wicket = wicket)).status)
            suspend fun undo() = assertEquals(HttpStatusCode.OK, client.delete("/matches/${match.id}/last") { bearerAuth("test-asha") }.status)

            repeat(6) { ball(it, a1.id, a2.id, b1.id, runs = 6) }
            ball(6, a2.id, a1.id, b2.id, runs = 1)
            repeat(3) { ball(7 + it, a1.id, a2.id, b2.id, runs = 6) }
            // The six that took her past 50, taken back and scored again.
            undo()
            ball(9, a1.id, a2.id, b2.id, runs = 6)
            ball(10, a1.id, a2.id, b2.id, wicket = Wicket(DismissalKind.BOWLED, a1.id))
            // The winning wicket, taken back and taken again.
            ball(11, b1.id, b2.id, a1.id, wicket = Wicket(DismissalKind.BOWLED, b1.id), innings = 2)
            undo()
            ball(11, b1.id, b2.id, a1.id, wicket = Wicket(DismissalKind.BOWLED, b1.id), innings = 2)

            val inbox = client.get("/notifications") { bearerAuth("test-dev") }.body<List<Notification>>()
            assertEquals(listOf(NotificationKind.MATCH_RESULT, NotificationKind.MILESTONE_RUNS, NotificationKind.MATCH_STARTED), inbox.map { it.kind })
            assertEquals(3, push.sent.size)
        }
    }

    @Test
    fun aResultCorrectedByUndoIsToldAgain() {
        val push = RecordingPushSender()
        apiTest(push) { client ->
            client.setUpProfile("asha")
            client.setUpProfile("dev", name = "Dev")
            client.put("/follows/player/asha") { bearerAuth("test-dev") }
            client.put("/me/push-token") { bearerAuth("test-dev"); jsonBody(PushTokenRequest("device-1")) }
            val match = client.createMatch("asha", overs = 20, teamA = SquadRequest("Strikers", listOf(SquadPlayer("Asha", "asha"), SquadPlayer("Bilal")))).match
            val (a1, a2) = match.teamA.players
            val (b1, b2) = match.teamB.players

            suspend fun ball(seq: Int, striker: String, nonStriker: String, bowler: String, runs: Int = 0, wicket: Wicket? = null, innings: Int = 1) =
                assertEquals(HttpStatusCode.OK, client.record("asha", match.id, Delivery(seq, innings, striker, nonStriker, bowler, runs, wicket = wicket)).status)

            ball(0, a1.id, a2.id, b1.id, runs = 6)
            ball(1, a1.id, a2.id, b1.id, wicket = Wicket(DismissalKind.BOWLED, a1.id))
            // The winning wicket was a mistake: taken back, a run scored, then the wicket the next ball.
            ball(2, b1.id, b2.id, a1.id, wicket = Wicket(DismissalKind.BOWLED, b1.id), innings = 2)
            assertEquals(HttpStatusCode.OK, client.delete("/matches/${match.id}/last") { bearerAuth("test-asha") }.status)
            ball(2, b1.id, b2.id, a1.id, runs = 1, innings = 2)
            ball(3, b2.id, b1.id, a1.id, wicket = Wicket(DismissalKind.BOWLED, b2.id), innings = 2)

            val results = client.get("/notifications") { bearerAuth("test-dev") }.body<List<Notification>>()
                .filter { it.kind == NotificationKind.MATCH_RESULT }
            assertEquals(listOf("Strikers won by 5 runs · Strikers 6/1 (0.2) · Royals 1/1 (0.2)", "Strikers won by 6 runs · Strikers 6/1 (0.2) · Royals 0/1 (0.1)"), results.map { it.detail })
        }
    }

    @Test
    fun aCorrectionPutBackTellsTheOriginalResultAgain() {
        val push = RecordingPushSender()
        apiTest(push) { client ->
            client.setUpProfile("asha")
            client.setUpProfile("dev", name = "Dev")
            client.put("/follows/player/asha") { bearerAuth("test-dev") }
            client.put("/me/push-token") { bearerAuth("test-dev"); jsonBody(PushTokenRequest("device-1")) }
            val match = client.createMatch("asha", overs = 20, teamA = SquadRequest("Strikers", listOf(SquadPlayer("Asha", "asha"), SquadPlayer("Bilal")))).match
            val (a1, a2) = match.teamA.players
            val (b1, b2) = match.teamB.players

            suspend fun ball(seq: Int, striker: String, nonStriker: String, bowler: String, runs: Int = 0, wicket: Wicket? = null, innings: Int = 1) =
                assertEquals(HttpStatusCode.OK, client.record("asha", match.id, Delivery(seq, innings, striker, nonStriker, bowler, runs, wicket = wicket)).status)
            suspend fun undo() = assertEquals(HttpStatusCode.OK, client.delete("/matches/${match.id}/last") { bearerAuth("test-asha") }.status)

            ball(0, a1.id, a2.id, b1.id, runs = 6)
            ball(1, a1.id, a2.id, b1.id, wicket = Wicket(DismissalKind.BOWLED, a1.id))
            ball(2, b1.id, b2.id, a1.id, wicket = Wicket(DismissalKind.BOWLED, b1.id), innings = 2)
            // Taken back for a run and a wicket: a different result.
            undo()
            ball(2, b1.id, b2.id, a1.id, runs = 1, innings = 2)
            ball(3, b2.id, b1.id, a1.id, wicket = Wicket(DismissalKind.BOWLED, b2.id), innings = 2)
            // That was the mistake: both taken back and the first wicket put back (#256).
            undo()
            undo()
            ball(2, b1.id, b2.id, a1.id, wicket = Wicket(DismissalKind.BOWLED, b1.id), innings = 2)

            val results = client.get("/notifications") { bearerAuth("test-dev") }.body<List<Notification>>()
                .filter { it.kind == NotificationKind.MATCH_RESULT }
            assertEquals(
                listOf(
                    "Strikers won by 6 runs · Strikers 6/1 (0.2) · Royals 0/1 (0.1)",
                    "Strikers won by 5 runs · Strikers 6/1 (0.2) · Royals 1/1 (0.2)",
                    "Strikers won by 6 runs · Strikers 6/1 (0.2) · Royals 0/1 (0.1)",
                ),
                results.map { it.detail },
            )
            assertEquals("Strikers vs Royals: Strikers won by 6 runs · Strikers 6/1 (0.2) · Royals 0/1 (0.1)", push.sent.last())
        }
    }

    @Test
    fun twoPlayersOfTheSameNameEachHaveTheirMilestoneTold() {
        val push = RecordingPushSender()
        apiTest(push) { client ->
            client.setUpProfile("asha")
            client.setUpProfile("rahul-a", name = "Rahul", phone = "+91 98765 11111")
            client.setUpProfile("rahul-b", name = "Rahul", phone = "+91 98765 22222")
            client.setUpProfile("dev", name = "Dev")
            client.put("/follows/player/rahul-a") { bearerAuth("test-dev") }
            client.put("/follows/player/rahul-b") { bearerAuth("test-dev") }
            val rahuls = SquadRequest("Strikers", listOf(SquadPlayer("Rahul", "rahul-a"), SquadPlayer("Rahul", "rahul-b")))
            val match = client.createMatch("asha", overs = 20, teamA = rahuls).match
            val (a, b) = match.teamA.players
            val (b1, b2) = match.teamB.players
            var seq = 0
            suspend fun ball(striker: String, nonStriker: String, bowler: String, runs: Int) =
                assertEquals(HttpStatusCode.OK, client.record("asha", match.id, Delivery(seq++, 1, striker, nonStriker, bowler, runs)).status)

            repeat(6) { ball(a.id, b.id, b1.id, 6) }
            repeat(6) { ball(b.id, a.id, b2.id, 6) }
            // Rahul A to 54, then Rahul B to 48.
            repeat(3) { ball(a.id, b.id, b1.id, 6) }
            ball(a.id, b.id, b1.id, 1)
            repeat(2) { ball(b.id, a.id, b1.id, 6) }
            // And Rahul B to 54 (#267).
            ball(a.id, b.id, b2.id, 1)
            ball(b.id, a.id, b2.id, 6)

            val milestones = client.get("/notifications") { bearerAuth("test-dev") }.body<List<Notification>>()
                .filter { it.kind == NotificationKind.MILESTONE_RUNS }
            assertEquals(listOf(50, 50), milestones.map { it.value })
            assertEquals(setOf(a.id, b.id), milestones.map { it.detail }.toSet())
        }
    }

    @Test
    fun unfollowingClearsTheLiveScoreNotification() {
        val push = RecordingPushSender()
        apiTest(push) { client ->
            client.setUpProfile("asha")
            client.setUpProfile("dev", name = "Dev")
            val team = client.post("/teams") { bearerAuth("test-asha"); jsonBody(TeamRequest("Strikers")) }.body<SavedTeam>()
            client.put("/follows/team/${team.id}") { bearerAuth("test-dev") }
            client.put("/me/push-token") { bearerAuth("test-dev"); jsonBody(PushTokenRequest("device-1")) }
            val strikers = SquadRequest("Strikers", listOf(SquadPlayer("Asha", "asha"), SquadPlayer("Bilal")), teamId = team.id)
            val match = client.createMatch("asha", overs = 20, teamA = strikers).match
            val (a1, a2) = match.teamA.players
            val b1 = match.teamB.players.first()
            repeat(6) { assertEquals(HttpStatusCode.OK, client.record("asha", match.id, Delivery(it, 1, a1.id, a2.id, b1.id, 0)).status) }
            assertEquals(listOf("live"), push.data.map { it.getValue("type") })

            client.delete("/follows/team/${team.id}") { bearerAuth("test-dev") }
            assertEquals(listOf("live", "live_ended"), push.data.map { it.getValue("type") })
            assertEquals(match.id, push.data.last().getValue("matchId"))
            assertEquals(listOf("device-1"), push.dataTokens.last())
        }
    }

    @Test
    fun unfollowingOneOfTwoWaysYouFollowAMatchKeepsItsLiveScore() {
        val push = RecordingPushSender()
        apiTest(push) { client ->
            client.setUpProfile("asha")
            client.setUpProfile("dev", name = "Dev")
            val team = client.post("/teams") { bearerAuth("test-asha"); jsonBody(TeamRequest("Strikers")) }.body<SavedTeam>()
            client.put("/follows/team/${team.id}") { bearerAuth("test-dev") }
            client.put("/follows/player/asha") { bearerAuth("test-dev") }
            client.put("/me/push-token") { bearerAuth("test-dev"); jsonBody(PushTokenRequest("device-1")) }
            val strikers = SquadRequest("Strikers", listOf(SquadPlayer("Asha", "asha"), SquadPlayer("Bilal")), teamId = team.id)
            val match = client.createMatch("asha", overs = 20, teamA = strikers).match
            val (a1, a2) = match.teamA.players
            client.record("asha", match.id, Delivery(0, 1, a1.id, a2.id, match.teamB.players.first().id, 1))

            client.delete("/follows/team/${team.id}") { bearerAuth("test-dev") }
            assertTrue(push.data.none { it["type"] == "live_ended" })
        }
    }

    @Test
    fun followsAreListedAndCanBeUndone() = apiTest { client ->
        client.setUpProfile("asha", name = "Asha Rao")
        client.setUpProfile("dev", name = "Dev")
        assertEquals(HttpStatusCode.BadRequest, client.put("/follows/player/dev") { bearerAuth("test-dev") }.status)
        assertEquals(HttpStatusCode.NotFound, client.put("/follows/team/nope") { bearerAuth("test-dev") }.status)
        client.put("/follows/player/asha") { bearerAuth("test-dev") }
        assertEquals(listOf(Follow(FollowType.PLAYER, "asha", "Asha Rao")), client.get("/follows") { bearerAuth("test-dev") }.body())
        val page = client.get("/players/asha") { bearerAuth("test-dev") }.body<PlayerPage>()
        assertTrue(page.following)
        assertEquals(1, page.followers)
        client.delete("/follows/player/asha") { bearerAuth("test-dev") }
        assertFalse(client.get("/players/asha") { bearerAuth("test-dev") }.body<PlayerPage>().following)
    }

    @Test
    fun feedPutsYourOwnMatchFirstAndSearchFindsThings() = apiTest { client ->
        client.setUpProfile("asha", name = "Asha Rao")
        client.setUpProfile("dev", name = "Dev")
        client.post("/teams") { bearerAuth("test-asha"); jsonBody(TeamRequest("Andheri Strikers")) }
        val theirs = client.createMatch("dev", teamA = squad("Powai XI", "x", "y")).match
        val mine = client.createMatch("asha", teamA = squad("Andheri Strikers", "a", "b")).match

        val feed = client.get("/feed") { bearerAuth("test-asha") }.body<TodayFeed>()
        assertEquals(listOf(mine.id), feed.mine.map { it.id })
        assertEquals(listOf(theirs.id), feed.live.map { it.id })

        val results = client.get("/search?q=andheri") { bearerAuth("test-dev") }.body<SearchResults>()
        assertEquals(listOf("Andheri Strikers"), results.teams.map { it.name })
        assertEquals(listOf(mine.id), results.matches.map { it.id })
        assertEquals(listOf("asha"), client.get("/search?q=asha") { bearerAuth("test-dev") }.body<SearchResults>().players.map { it.profileId })
    }

    @Test
    fun feedPinsLiveMatchesAboveNewerFixturesUnderAll() = apiTest { client ->
        client.setUpProfile("asha")
        client.setUpProfile("dev")
        val live = client.createMatch("asha").match
        suspend fun fixture() = client.post("/matches") {
            bearerAuth("test-asha")
            jsonBody(com.harsh.desicrics.api.CreateMatchRequest(squad("A"), squad("B"), 5, pending = true, scheduledAt = 1_800_000_000_000L))
        }.body<MatchDetails>().match
        val first = fixture()
        val second = fixture()
        suspend fun page(query: String = "") = client.get("/feed/matches$query") { bearerAuth("test-dev") }.body<List<com.harsh.desicrics.model.Match>>()

        // The live match was made first but comes before the newer fixtures.
        val all = page()
        assertEquals(live.id, all.first().id)
        assertEquals(setOf(first.id, second.id), all.drop(1).map { it.id }.toSet())
        // Later pages go on from the last fixture and never repeat the live match.
        val (newer, older) = all.drop(1)
        assertEquals(listOf(older.id), page("?before=${newer.createdAt}&id=${newer.id}").map { it.id })
        assertEquals(emptyList(), page("?before=${older.createdAt}&id=${older.id}"))
        // A status filter keeps plain newest-first order.
        assertEquals(listOf(newer.id, older.id), page("?status=SCHEDULED").map { it.id })
        assertEquals(listOf(live.id), page("?status=IN_PROGRESS").map { it.id })
    }

    @Test
    fun aMatchYouJustFinishedStaysOnYourHome() = apiTest { client ->
        client.setUpProfile("asha")
        val match = client.createMatch("asha").match
        val (a1, a2) = match.teamA.players
        val (b1, b2) = match.teamB.players
        // One over for Strikers, then Royals (two players) are all out to the first ball.
        repeat(6) { seq -> client.record("asha", match.id, Delivery(seq, 1, a1.id, a2.id, b1.id, runsOffBat = if (seq == 0) 4 else 0)) }
        client.record("asha", match.id, Delivery(6, 2, b1.id, b2.id, a1.id, wicket = Wicket(DismissalKind.BOWLED, b1.id)))

        val feed = client.get("/feed") { bearerAuth("test-asha") }.body<TodayFeed>()
        assertEquals(emptyList(), feed.mine)
        assertEquals(listOf(match.id), feed.myRecent.map { it.id })
        assertEquals(MatchStatus.COMPLETED, feed.myRecent.single().status)
        // Someone else's feed doesn't count it as theirs.
        assertEquals(emptyList(), client.get("/feed") { bearerAuth("test-dev") }.body<TodayFeed>().myRecent)
    }

    @Test
    fun watchersGetEveryBallLive() = apiTest { client ->
        client.setUpProfile("asha")
        val match = client.createMatch("asha").match
        val (a1, a2) = match.teamA.players
        val b1 = match.teamB.players.first()
        client.webSocket("/matches/${match.id}/live", request = { bearerAuth("test-dev") }) {
            assertTrue(receiveDeserialized<MatchDetails>().deliveries.isEmpty())
            client.record("asha", match.id, Delivery(0, 1, a1.id, a2.id, b1.id, runsOffBat = 4))
            assertEquals("Strikers 4/0 (0.1)", receiveDeserialized<MatchDetails>().match.scoreSummary)
        }
    }

    @Test
    fun anyoneWithALinkGetsEveryBallLiveWithoutSigningIn() = apiTest { client ->
        client.setUpProfile("asha")
        val match = client.createMatch("asha").match
        val (a1, a2) = match.teamA.players
        val b1 = match.teamB.players.first()

        val details = client.get("/public/matches/${match.id}").body<MatchDetails>()
        assertEquals(match.teamA.name, details.match.teamA.name)
        assertEquals("", details.match.createdBy)
        assertEquals("", details.match.scorerUid)
        assertEquals(HttpStatusCode.NotFound, client.get("/public/matches/nope").status)

        client.webSocket("/public/matches/${match.id}/live") {
            assertTrue(receiveDeserialized<MatchDetails>().deliveries.isEmpty())
            client.record("asha", match.id, Delivery(0, 1, a1.id, a2.id, b1.id, runsOffBat = 4))
            val update = receiveDeserialized<MatchDetails>()
            assertEquals("Strikers 4/0 (0.1)", update.match.scoreSummary)
            assertEquals("", update.match.scorerUid)
        }
    }

    @Test
    fun anyoneCanOpenAMatchLink() = apiTest { client ->
        client.setUpProfile("asha")
        val match = client.createMatch("asha", teamA = squad("Strikers <script>", "Asha", "Bilal")).match
        val page = client.get("/m/${match.id}")
        assertEquals(HttpStatusCode.OK, page.status)
        val html = page.bodyAsText()
        assertTrue("Strikers &lt;script&gt;" in html)
        assertTrue("http-equiv=\"refresh\"" in html)
        // Link previews (WhatsApp and the like) name the match.
        assertTrue("<meta property=\"og:title\" content=\"Strikers &lt;script&gt; vs " in html)
        assertTrue("<meta property=\"og:description\" content=\"Live · " in html)
        assertEquals(HttpStatusCode.NotFound, client.get("/m/nope").status)
    }
}
