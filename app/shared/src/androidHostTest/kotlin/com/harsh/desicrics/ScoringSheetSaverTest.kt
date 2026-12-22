package com.harsh.desicrics

import androidx.compose.runtime.saveable.SaverScope
import com.harsh.desicrics.model.ExtraType
import com.harsh.desicrics.model.Player
import com.harsh.desicrics.ui.match.ScoringSheet
import com.harsh.desicrics.ui.match.ScoringSheetSaver
import kotlin.test.Test
import kotlin.test.assertEquals

/** The match screen's open sheet is saved when the activity is (rotation, going to the background) (#233). */
class ScoringSheetSaverTest {

    private val scope = SaverScope { true }
    private val rohan = Player("a0", "Rohan")

    @Test
    fun everySheetSurvivesBeingSaved() {
        val sheets = listOf(
            null, ScoringSheet.Striker, ScoringSheet.NonStriker, ScoringSheet.Bowler, ScoringSheet.Wicket,
            ScoringSheet.BatterOptions(rohan), ScoringSheet.BowlerOptions, ScoringSheet.ReplaceBowler, ScoringSheet.MatchOptions,
            ScoringSheet.EndMatch, ScoringSheet.Declare, ScoringSheet.ConfirmRetire(rohan, out = true), ScoringSheet.Penalty,
            ScoringSheet.ReviseTarget, ScoringSheet.Zone(4, noBall = true), ScoringSheet.Share, ScoringSheet.ShareCard("score"),
        ) + ExtraType.entries.map { ScoringSheet.Extra(it) }
        for (sheet in sheets) {
            val saved = with(ScoringSheetSaver) { scope.save(sheet) }
            assertEquals(sheet, saved?.let { ScoringSheetSaver.restore(it) })
        }
    }
}
