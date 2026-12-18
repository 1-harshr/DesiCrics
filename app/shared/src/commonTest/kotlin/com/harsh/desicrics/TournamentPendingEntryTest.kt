package com.harsh.desicrics

import com.harsh.desicrics.model.EntryStatus
import com.harsh.desicrics.model.TeamRole
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.model.Tournament
import com.harsh.desicrics.model.TournamentDetails
import com.harsh.desicrics.model.TournamentFormat
import com.harsh.desicrics.model.TournamentTeam
import com.harsh.desicrics.ui.tournament.TournamentUiState
import kotlin.test.Test
import kotlin.test.assertEquals

/** A team admin's own request to enter shows as waiting for the organiser (#130). */
class TournamentPendingEntryTest {

    private val teams = listOf(
        TournamentTeam("mine", "QA Strikers", 1, status = EntryStatus.PENDING),
        TournamentTeam("other", "Powai XI", 2, status = EntryStatus.PENDING),
        TournamentTeam("in", "Andheri", 3),
    )

    private fun state(myTeams: List<TeamSummary>) = TournamentUiState(
        myId = "me",
        loading = false,
        details = TournamentDetails(Tournament("x", "QA Cup", format = TournamentFormat.KNOCKOUT, oversPerInnings = 10, createdBy = "org", teams = teams)),
        myTeams = myTeams,
    )

    @Test
    fun onlyTeamsTheCallerRunsAndThatWaitAreTheirs() {
        val admin = state(listOf(TeamSummary("mine", "QA Strikers", "", 5, TeamRole.ADMIN), TeamSummary("in", "Andheri", "", 5, TeamRole.ADMIN)))
        assertEquals(listOf("mine"), admin.myPendingTeams.map { it.teamId })
    }

    @Test
    fun aMemberWhoIsntAnAdminHasNoPendingEntry() {
        val member = state(listOf(TeamSummary("mine", "QA Strikers", "", 5, TeamRole.MEMBER)))
        assertEquals(emptyList(), member.myPendingTeams)
    }
}
