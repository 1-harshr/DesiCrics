package com.harsh.desicrics

import com.harsh.desicrics.model.FixtureInfo
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchStatus
import com.harsh.desicrics.model.Organiser
import com.harsh.desicrics.model.OrganiserRole
import com.harsh.desicrics.model.SavedTeam
import com.harsh.desicrics.model.Stage
import com.harsh.desicrics.model.Team
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.TossDecision
import com.harsh.desicrics.model.Tournament
import com.harsh.desicrics.model.TournamentFormat
import com.harsh.desicrics.ui.match.FixtureSetup
import com.harsh.desicrics.ui.match.checking
import com.harsh.desicrics.ui.match.fixtureSetup
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A fixture whose tournament or teams don't load says so, instead of hiding the organiser's Start (#95). */
class FixtureSetupTest {

    private val fixture = Match(
        "m", "org", 0, Team("Strikers", emptyList(), teamId = "a"), Team("Powai XI", emptyList(), teamId = "b"), 10, TeamSide.A, TossDecision.BAT,
        status = MatchStatus.SCHEDULED, fixture = FixtureInfo("t", Stage.FINAL, 1, 1),
    )
    private val tournament = Tournament("t", "QA Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 10, createdBy = "org", organisers = listOf(Organiser("org", "Org", OrganiserRole.ORGANISER)))
    private fun saved(id: String) = SavedTeam(id, id, "", "org", emptyList())
    private val offline: suspend (String) -> Nothing = { throw IllegalStateException("offline") }

    @Test
    fun everythingLoadedLetsTheOrganiserStart() = runTest {
        val setup = fixtureSetup(fixture, "org", { tournament }, { saved(it) })
        assertTrue(setup.canStart)
        assertFalse(setup.loadFailed)
        assertEquals("a", setup.teamA?.id)
    }

    @Test
    fun aTournamentThatDoesntLoadIsAFailureNotAViewer() = runTest {
        val setup = fixtureSetup(fixture, "org", offline, { saved(it) })
        assertTrue(setup.loadFailed)
    }

    @Test
    fun oneTeamThatDoesntLoadIsAFailureForTheOrganiser() = runTest {
        val setup = fixtureSetup(fixture, "org", { tournament }, { if (it == "b") throw IllegalStateException("offline") else saved(it) })
        assertTrue(setup.loadFailed)
    }

    @Test
    fun aViewerDoesntNeedTheTeams() = runTest {
        val setup = fixtureSetup(fixture, "someone", { tournament }, offline)
        assertFalse(setup.canStart)
        assertFalse(setup.loadFailed)
    }

    @Test
    fun aOneGroupLeagueFixtureSaysMatchdayNotGroupA() = runTest {
        // #198: the fixture page labels a league fixture with the tournament's group count.
        assertEquals(1, fixtureSetup(fixture, "someone", { tournament.copy(format = TournamentFormat.ROUND_ROBIN) }, offline).groups)
        assertEquals(3, fixtureSetup(fixture, "someone", { tournament.copy(format = TournamentFormat.GROUPS_KNOCKOUT, groups = 3) }, offline).groups)
    }

    @Test
    fun aFirstLoadStillRunningIsCheckingNotWaiting() {
        val none: FixtureSetup? = null
        assertTrue(none.checking)
        assertTrue(FixtureSetup(canStart = false, teamA = null, teamB = null, loading = true).checking)
    }

    @Test
    fun aLoadedOrFailedSetupIsNotChecking() {
        assertFalse(FixtureSetup(canStart = false, teamA = null, teamB = null).checking)
        assertFalse(FixtureSetup(canStart = true, teamA = null, teamB = null).checking)
        // A retry keeps the error on show with its own spinner.
        assertFalse(FixtureSetup(canStart = false, teamA = null, teamB = null, loadFailed = true, loading = true).checking)
    }
}
