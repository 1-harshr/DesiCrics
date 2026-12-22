package com.harsh.desicrics

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.model.SavedTeam
import com.harsh.desicrics.model.TeamMember
import com.harsh.desicrics.model.TeamRole
import com.harsh.desicrics.ui.newmatch.SquadSheet
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** A fixture's squad from a saved team can't be cut to one player, which Start would then refuse (#245). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class SquadSheetTest {

    @get:Rule
    val compose = createComposeRule()

    private val used = mutableListOf<Int>()

    // Player photos load through the app's image client.
    @Before
    fun setUp() {
        startKoin { modules(module { single { ApiConfig("http://localhost") } }) }
    }

    @After
    fun tearDown() = stopKoin()

    private val team = SavedTeam(
        id = "kothrud",
        name = "Kothrud Kings",
        city = "Pune",
        createdBy = "asha",
        members = listOf("Asha", "Dev", "Ravi").map { TeamMember(PlayerSummary(it.lowercase(), it), TeamRole.MEMBER) },
    )

    private fun open(initial: Set<String>, minPlayers: Int) = compose.setContent {
        DesiTheme(darkTheme = false) {
            SquadSheet(team, initial, null, null, onDone = { players, _, _ -> used += players.size }, onDismiss = {}, minPlayers = minPlayers)
        }
    }

    @Test
    fun oneTickedPlayerIsRefusedWhenTwoAreNeeded() {
        open(setOf("asha", "dev"), minPlayers = 2)
        // Dev's row; the captain and keeper chips also say Dev.
        compose.onAllNodesWithText("Dev")[0].performClick()
        compose.onNodeWithText("Tick at least 2 players.").performScrollTo()
        compose.onNodeWithText("Use 1 player").performScrollTo().assertIsNotEnabled().performClick()
        assertEquals(emptyList(), used)
    }

    @Test
    fun twoTickedPlayersCanBeUsed() {
        open(setOf("asha", "dev"), minPlayers = 2)
        compose.onNodeWithText("Use 2 players").performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf(2), used)
    }

    @Test
    fun withoutAMinimumOnePlayerIsFine() {
        // New match lets guests be added after the saved team's squad.
        open(setOf("asha"), minPlayers = 0)
        compose.onNodeWithText("Use 1 player").performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf(1), used)
    }
}
