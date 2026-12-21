package com.harsh.desicrics

import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.SavedTeam
import com.harsh.desicrics.model.TeamMember
import com.harsh.desicrics.model.TeamRole
import com.harsh.desicrics.ui.teams.TeamUiState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the leave sheet tells the caller before they leave (#22). */
class TeamLeaveTest {

    private fun member(id: String, role: TeamRole = TeamRole.MEMBER, placeholder: Boolean = false) =
        TeamMember(PlayerSummary(id, id, isPlaceholder = placeholder), role)

    private fun state(vararg members: TeamMember, inUse: Boolean = false) =
        TeamUiState(myId = "asha", loading = false, team = SavedTeam("t", "QA Orphan", "", "asha", members.toList(), inUse = inUse))

    @Test
    fun theOnlyMemberIsWarnedThatLeavingDeletesTheTeam() {
        val alone = state(member("asha", TeamRole.ADMIN))
        assertTrue(alone.leaveDeletesTeam)
        assertFalse(alone.mustHandOver)
    }

    @Test
    fun aTeamWithMatchesIsntOfferedForDeletion() {
        // #197: the server would refuse, so the sheet asks for someone to take over instead.
        val withHistory = state(member("asha", TeamRole.ADMIN), member("p-zoya", placeholder = true), inUse = true)
        assertTrue(withHistory.leaveNeedsAdmin)
        assertFalse(withHistory.leaveDeletesTeam)
        assertFalse(withHistory.mustHandOver)
        assertFalse(state(member("asha", TeamRole.ADMIN)).leaveNeedsAdmin)
    }

    @Test
    fun placeholdersDontCountAsSomeoneToHandOverTo() {
        val withPlaceholder = state(member("asha", TeamRole.ADMIN), member("p-zoya", placeholder = true))
        assertTrue(withPlaceholder.leaveDeletesTeam)
        assertFalse(withPlaceholder.mustHandOver)
    }

    @Test
    fun theLastAdminWithTeammatesHandsOverFirst() {
        val withDev = state(member("asha", TeamRole.ADMIN), member("dev"))
        assertTrue(withDev.mustHandOver)
        assertFalse(withDev.leaveDeletesTeam)
    }

    @Test
    fun aMemberOrOneOfTwoAdminsJustLeaves() {
        val asMember = state(member("asha"), member("dev", TeamRole.ADMIN))
        val twoAdmins = state(member("asha", TeamRole.ADMIN), member("dev", TeamRole.ADMIN))
        for (it in listOf(asMember, twoAdmins)) {
            assertFalse(it.mustHandOver)
            assertFalse(it.leaveDeletesTeam)
        }
    }
}
