package com.harsh.desicrics.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A fixture whose time went by without starting says so instead of Upcoming (#131). */
class MatchOverdueTest {

    private val now = 1_800_000_000_000L
    private fun match(status: MatchStatus, scheduledAt: Long?) =
        Match("m", "u", 0, Team("A", emptyList()), Team("B", emptyList()), 10, TeamSide.A, TossDecision.BAT, status = status, scheduledAt = scheduledAt)

    @Test
    fun aScheduledMatchPastItsTimeIsOverdue() = assertTrue(match(MatchStatus.SCHEDULED, now - 60_000).isOverdue(now))

    @Test
    fun aScheduledMatchStillToComeIsNot() = assertFalse(match(MatchStatus.SCHEDULED, now + 60_000).isOverdue(now))

    @Test
    fun aMatchWithNoTimeIsNot() = assertFalse(match(MatchStatus.SCHEDULED, null).isOverdue(now))

    @Test
    fun aMatchThatStartedIsNot() = assertFalse(match(MatchStatus.IN_PROGRESS, now - 60_000).isOverdue(now))
}
