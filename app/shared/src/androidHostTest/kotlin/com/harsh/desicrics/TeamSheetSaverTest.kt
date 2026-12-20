package com.harsh.desicrics

import androidx.compose.runtime.saveable.SaverScope
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.TeamMember
import com.harsh.desicrics.model.TeamRole
import com.harsh.desicrics.ui.teams.TeamSheet
import com.harsh.desicrics.ui.teams.TeamSheetSaver
import kotlin.test.Test
import kotlin.test.assertEquals

/** The team screen's open sheet is saved when the activity is (rotation, going to the background) (#114). */
class TeamSheetSaverTest {

    private val scope = SaverScope { true }
    private val kedar = TeamMember(PlayerSummary("p-1", "Kedar Shah", isPlaceholder = true), TeamRole.MEMBER, claimCode = "BHUUQ5")

    @Test
    fun everySheetSurvivesBeingSaved() {
        val sheets = listOf(
            null, TeamSheet.Add, TeamSheet.Invite, TeamSheet.Rename, TeamSheet.Squad,
            TeamSheet.Member(kedar), TeamSheet.ConfirmRemove(kedar),
        )
        for (sheet in sheets) {
            val saved = with(TeamSheetSaver) { scope.save(sheet) }!!
            assertEquals(sheet, TeamSheetSaver.restore(saved))
        }
    }
}
