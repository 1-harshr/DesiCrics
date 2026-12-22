package com.harsh.desicrics.tournament

import com.harsh.desicrics.model.InningsScore
import com.harsh.desicrics.model.MarginUnit
import com.harsh.desicrics.model.Match
import com.harsh.desicrics.model.MatchResult
import com.harsh.desicrics.model.MatchStatus
import com.harsh.desicrics.model.PointsRow
import com.harsh.desicrics.model.Stage
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.model.Tournament
import com.harsh.desicrics.model.TournamentFormat
import com.harsh.desicrics.model.TournamentTeam

/** A fixture to create: who plays whom, and where it sits. Team IDs are saved teams. */
data class PlannedFixture(
    val stage: Stage,
    val round: Int,
    val number: Int,
    val teamA: String,
    val teamB: String,
    val group: Int? = null,
)

/**
 * Tournament structure, as pure functions of the teams and the fixtures played so far, so the app and the
 * server agree and every format is easy to test.
 *
 * Fixtures are made a round at a time: [firstRound] when the organiser starts the tournament, then
 * [nextRound] whenever a fixture finishes, which returns the next round once the current one is complete.
 * A tied knockout match goes to the higher seed, since there's no super over yet: by entry in a knockout,
 * by league finish in a league's playoffs.
 */
object TournamentEngine {

    /** Snake order (1-2-3-3-2-1…) so every group gets a fair spread of seeds. */
    fun assignGroups(teams: List<TournamentTeam>, groups: Int): List<TournamentTeam> =
        teams.sortedBy { it.seed }.mapIndexed { i, team ->
            val pass = i / groups
            val slot = i % groups
            team.copy(group = if (pass % 2 == 0) slot else groups - 1 - slot)
        }

    fun firstRound(tournament: Tournament): List<PlannedFixture> {
        val teams = tournament.confirmedTeams.sortedBy { it.seed }
        return when (tournament.format) {
            TournamentFormat.KNOCKOUT -> knockoutRound(round = 1, entrants = teams.drop(byeCount(teams.size)), field = teams.size)
            TournamentFormat.ROUND_ROBIN, TournamentFormat.BOX_LEAGUE -> league(teams.map { it.copy(group = 0) })
            TournamentFormat.GROUPS_KNOCKOUT -> league(teams)
            TournamentFormat.DOUBLE_OUT -> pairUp(round = 1, teams, Stage.ROUND)
            TournamentFormat.BEST_OF_THREE -> listOf(PlannedFixture(Stage.MATCH, 1, 1, teams[0].teamId, teams[1].teamId))
            TournamentFormat.CUSTOM -> emptyList()
        }
    }

    /** The next round, once every fixture so far has finished; empty while one is still to play or when it's over. */
    fun nextRound(tournament: Tournament, fixtures: List<Match>): List<PlannedFixture> {
        if (fixtures.isEmpty() || fixtures.any { it.status != MatchStatus.COMPLETED }) return emptyList()
        if (champion(tournament, fixtures) != null) return emptyList()
        val teams = tournament.confirmedTeams.sortedBy { it.seed }
        val round = fixtures.maxOf { it.fixture!!.round }
        val latest = fixtures.filter { it.fixture!!.round == round }
        return when (tournament.format) {
            TournamentFormat.KNOCKOUT -> {
                // Top seeds who had byes join the winners of round 1.
                val byes = if (round == 1) byes(tournament) else emptyList()
                knockoutRound(round + 1, (byes + latest.map { winner(tournament, it, fixtures) }).sortedBy { it.seed })
            }
            TournamentFormat.ROUND_ROBIN, TournamentFormat.GROUPS_KNOCKOUT, TournamentFormat.BOX_LEAGUE -> {
                val advance = advanceCount(tournament)
                if (advance == 0) return emptyList()
                // Playoffs are seeded by league finish, with byes for the top seeds when the qualifiers don't
                // make a full bracket (three groups sending two each, say).
                val seeds = playoffSeeds(tournament, fixtures, advance)
                val playoffSeed = seeds.associate { it.teamId to it.seed }
                // Teams from the same group are kept apart where the draw allows, so nobody replays a group game first up (#246).
                val apart = tournament.groups > 1
                if (latest.first().fixture!!.stage == Stage.LEAGUE) {
                    knockoutRound(round + 1, seeds.drop(byeCount(seeds.size)), field = seeds.size, separateGroups = apart)
                } else {
                    val firstPlayoff = fixtures.any { it.fixture!!.round == round - 1 && it.fixture.stage == Stage.LEAGUE }
                    val byes = if (firstPlayoff) seeds.take(byeCount(seeds.size)) else emptyList()
                    val winners = latest.map { match -> winner(tournament, match, fixtures).let { team -> seeds.first { it.teamId == team.teamId } } }
                    knockoutRound(round + 1, (byes + winners).sortedBy { playoffSeed[it.teamId] }, separateGroups = apart)
                }
            }
            TournamentFormat.DOUBLE_OUT -> {
                val losses = lossCounts(tournament, fixtures)
                val alive = teams.filter { (losses[it.teamId] ?: 0) < 2 }
                if (alive.size == 2) listOf(PlannedFixture(Stage.FINAL, round + 1, 1, alive[0].teamId, alive[1].teamId))
                else {
                    val (clean, once) = alive.partition { (losses[it.teamId] ?: 0) == 0 }
                    doubleOutRound(round + 1, clean, once)
                }
            }
            TournamentFormat.BEST_OF_THREE ->
                if (fixtures.size >= 3) emptyList()
                else listOf(PlannedFixture(Stage.MATCH, round + 1, 1, teams[0].teamId, teams[1].teamId))
            TournamentFormat.CUSTOM -> emptyList()
        }
    }

    /**
     * The top seeds who skip a knockout's first round, best first. Empty for other formats or a full
     * bracket (2, 4, 8… teams).
     */
    fun byes(tournament: Tournament): List<TournamentTeam> {
        if (tournament.format != TournamentFormat.KNOCKOUT) return emptyList()
        val teams = tournament.confirmedTeams.sortedBy { it.seed }
        return teams.take(byeCount(teams.size))
    }

    /**
     * The top playoff seeds who skip the first playoff round after a league, best first, once the league is
     * finished. Empty while it's still being played, without playoffs, or when the qualifiers make a full
     * bracket (2, 4, 8… teams).
     */
    fun playoffByes(tournament: Tournament, fixtures: List<Match>): List<TournamentTeam> {
        val advance = advanceCount(tournament)
        if (tournament.format !in setOf(TournamentFormat.ROUND_ROBIN, TournamentFormat.GROUPS_KNOCKOUT, TournamentFormat.BOX_LEAGUE) || advance == 0) return emptyList()
        val league = fixtures.filter { it.fixture?.stage == Stage.LEAGUE }
        if (league.isEmpty() || league.any { it.status != MatchStatus.COMPLETED }) return emptyList()
        val seeds = playoffSeeds(tournament, fixtures, advance)
        return seeds.take(byeCount(seeds.size))
    }

    /**
     * The fixtures [nextRound] made after [match]'s round, which a different result there could change: every
     * later round except the league itself, which [firstRound] made up front. If [match] is reopened, these
     * wait (while none has started) and are settled against its new result when it finishes. Custom
     * tournaments' fixtures are the organiser's own, so none.
     */
    fun madeAfter(tournament: Tournament, fixtures: List<Match>, match: Match): List<Match> {
        val round = match.fixture?.round ?: return emptyList()
        if (tournament.format == TournamentFormat.CUSTOM) return emptyList()
        return fixtures.filter { it.id != match.id && it.fixture != null && it.fixture.round > round && it.fixture.stage != Stage.LEAGUE }
    }

    /**
     * Whether [match], a fixture [nextRound] made, has to wait for a reopened fixture in an earlier round:
     * true when a different result there could change who plays it (or whether it's needed at all), so it
     * can't be started or ended yet. A fixture the reopened one can't affect, such as the other semi-final
     * of two bye teams, can go ahead (#244). League fixtures are made up front and custom ones are the
     * organiser's own, so they never wait. A reopened league fixture holds up every playoff, since its
     * margin moves the table too.
     */
    fun waitsForReopened(tournament: Tournament, fixtures: List<Match>, match: Match): Boolean {
        val info = match.fixture ?: return false
        if (info.stage == Stage.LEAGUE || tournament.format == TournamentFormat.CUSTOM) return false
        val earlier = fixtures.filter { it.id != match.id && it.fixture != null && it.fixture.round < info.round }
        val open = earlier.filter { it.status != MatchStatus.COMPLETED }
        if (open.isEmpty()) return false
        if (open.size > MAX_REOPENED || open.any { it.fixture!!.stage == Stage.LEAGUE }) return true
        // Every way the reopened fixtures could end. A tie or no result sends the higher seed through, the same
        // as that team winning, so a win for either side covers it.
        var outcomes = listOf(earlier)
        for (reopened in open) {
            outcomes = outcomes.flatMap { played ->
                TeamSide.entries.map { side ->
                    val result = MatchResult(side, 1, MarginUnit.RUNS)
                    played.map { if (it.id == reopened.id) it.copy(status = MatchStatus.COMPLETED, result = result) else it }
                }
            }
        }
        return outcomes.any { played ->
            val planned = nextRound(tournament, played).firstOrNull { it.stage == info.stage && it.round == info.round && it.number == info.number }
            planned == null || planned.teamA != match.teamA.teamId || planned.teamB != match.teamB.teamId
        }
    }

    /** More reopened fixtures than this at once and a later fixture just waits, rather than trying every result. */
    private const val MAX_REOPENED = 8

    /** The winner's team ID once the tournament is decided, else null. Custom tournaments have none. */
    fun champion(tournament: Tournament, fixtures: List<Match>): String? {
        val teams = tournament.confirmedTeams.sortedBy { it.seed }
        val done = fixtures.filter { it.status == MatchStatus.COMPLETED }
        return when (tournament.format) {
            TournamentFormat.KNOCKOUT, TournamentFormat.BOX_LEAGUE, TournamentFormat.GROUPS_KNOCKOUT ->
                done.firstOrNull { it.fixture?.stage == Stage.FINAL }?.let { winner(tournament, it, fixtures).teamId }
            TournamentFormat.ROUND_ROBIN ->
                if (advanceCount(tournament) == 0) {
                    val league = fixtures.filter { it.fixture?.stage == Stage.LEAGUE }
                    if (league.isNotEmpty() && league.all { it.status == MatchStatus.COMPLETED }) pointsTable(tournament, fixtures, 0).first().teamId
                    else null
                } else done.firstOrNull { it.fixture?.stage == Stage.FINAL }?.let { winner(tournament, it, fixtures).teamId }
            TournamentFormat.DOUBLE_OUT -> {
                val losses = lossCounts(tournament, done)
                val alive = teams.filter { (losses[it.teamId] ?: 0) < 2 }
                done.firstOrNull { it.fixture?.stage == Stage.FINAL }?.let { winner(tournament, it).teamId }
                    ?: alive.singleOrNull()?.teamId
            }
            TournamentFormat.BEST_OF_THREE -> {
                val wins = done.mapNotNull { match -> match.result?.winner?.let { match.team(it).teamId } }.groupingBy { it }.eachCount()
                wins.entries.firstOrNull { it.value >= 2 }?.key
                    ?: if (done.size >= 3) teams.maxBy { wins[it.teamId] ?: 0 }.teamId else null
            }
            TournamentFormat.CUSTOM -> null
        }
    }

    /**
     * A group's table from its completed league fixtures, best first: points, then net run rate, then wins.
     * An all-out side counts as having batted its full overs, as in the playing conditions NRR comes from.
     * Only matches played to a finish count towards NRR; abandoned, conceded and walked-over ones don't.
     */
    fun pointsTable(tournament: Tournament, fixtures: List<Match>, group: Int): List<PointsRow> {
        val members = tournament.confirmedTeams.filter { (it.group ?: 0) == group }
        val rows = members.associate { it.teamId to PointsRow(it.teamId, it.name) }.toMutableMap()
        val league = fixtures.filter { it.fixture?.stage == Stage.LEAGUE && it.fixture.group == group && it.status == MatchStatus.COMPLETED }
        for (match in league) {
            val result = match.result ?: continue
            for (side in listOf(match.teamA, match.teamB)) {
                val id = side.teamId ?: continue
                val row = rows[id] ?: continue
                val mySide = if (side === match.teamA) TeamSide.A else TeamSide.B
                val batting = match.innings.firstOrNull { it.battingSide == mySide }
                val bowling = match.innings.firstOrNull { it.battingSide != mySide }
                fun faced(score: InningsScore?) =
                    score?.let { if (it.allOut) it.maxBalls ?: (match.oversPerInnings * 6) else it.legalBalls } ?: 0
                val forNrr = result.ending == null
                rows[id] = if (!forNrr) row.copy(
                    played = row.played + 1,
                    won = row.won + if (result.winner == mySide) 1 else 0,
                    lost = row.lost + if (result.winner == mySide.other) 1 else 0,
                    noResult = row.noResult + if (result.isNoResult) 1 else 0,
                ) else row.copy(
                    played = row.played + 1,
                    won = row.won + if (result.winner == mySide) 1 else 0,
                    lost = row.lost + if (result.winner == mySide.other) 1 else 0,
                    tied = row.tied + if (result.isTie) 1 else 0,
                    runsFor = row.runsFor + (batting?.runs ?: 0),
                    ballsFaced = row.ballsFaced + faced(batting),
                    runsAgainst = row.runsAgainst + (bowling?.runs ?: 0),
                    ballsBowled = row.ballsBowled + faced(bowling),
                )
            }
        }
        val seeds = members.associate { it.teamId to it.seed }
        return rows.values.sortedWith(
            compareByDescending<PointsRow> { it.points }.thenByDescending { it.netRunRate }.thenByDescending { it.won }.thenBy { seeds[it.teamId] },
        )
    }

    /** How many teams a bracket of [teams] leaves without a first-round opponent. */
    private fun byeCount(teams: Int): Int {
        var size = 1
        while (size < teams) size *= 2
        return size - teams
    }

    /**
     * Pairs [entrants] (in seed order) strongest against weakest. The stage is named by [field], everyone
     * still in it, so a first round with byes is still a quarter-final when eight places are left.
     *
     * With [separateGroups], a pairing of two teams from the same group swaps its lower team with the nearest
     * other pairing's, when that leaves both pairings with teams from different groups (A1 v B2 rather than
     * A1 v A2). When no swap does, as in a final between two teams from one group, they play.
     */
    private fun knockoutRound(
        round: Int,
        entrants: List<TournamentTeam>,
        field: Int = entrants.size,
        separateGroups: Boolean = false,
    ): List<PlannedFixture> {
        if (entrants.size < 2) return emptyList()
        val stage = when (field) {
            2 -> Stage.FINAL
            in 3..4 -> Stage.SEMIFINAL
            in 5..8 -> Stage.QUARTERFINAL
            else -> Stage.ROUND
        }
        val pairs = (0 until entrants.size / 2).map { i -> entrants[i] to entrants[entrants.size - 1 - i] }.toMutableList()
        if (separateGroups) {
            fun apart(a: TournamentTeam, b: TournamentTeam) = a.group == null || b.group == null || a.group != b.group
            for (i in pairs.indices) {
                val (top, bottom) = pairs[i]
                if (apart(top, bottom)) continue
                val swap = pairs.indices.filter { it != i }.sortedBy { kotlin.math.abs(it - i) }.firstOrNull { j ->
                    val (otherTop, otherBottom) = pairs[j]
                    apart(top, otherBottom) && apart(otherTop, bottom)
                } ?: continue
                pairs[i] = top to pairs[swap].second
                pairs[swap] = pairs[swap].first to bottom
            }
        }
        return pairs.mapIndexed { i, (a, b) -> PlannedFixture(stage, round, i + 1, a.teamId, b.teamId) }
    }

    /** Every team plays every other in its group once, by the circle method, one matchday per round. */
    private fun league(teams: List<TournamentTeam>): List<PlannedFixture> {
        val fixtures = mutableListOf<PlannedFixture>()
        for ((group, members) in teams.groupBy { it.group ?: 0 }.entries.sortedBy { it.key }) {
            val ids: MutableList<String?> = members.sortedBy { it.seed }.map { it.teamId }.toMutableList()
            if (ids.size % 2 == 1) ids += null // a bye each matchday
            val rounds = ids.size - 1
            for (r in 0 until rounds) {
                var number = fixtures.count { it.round == r + 1 }
                for (i in 0 until ids.size / 2) {
                    val home = ids[i]
                    val away = ids[ids.size - 1 - i]
                    if (home != null && away != null) fixtures += PlannedFixture(Stage.LEAGUE, r + 1, ++number, home, away, group)
                }
                // Keep the first team fixed and rotate the rest.
                ids.add(1, ids.removeAt(ids.size - 1))
            }
        }
        return fixtures
    }

    /** Group winners first, then runners-up, and so on; within each place, better record first. */
    private fun playoffSeeds(tournament: Tournament, fixtures: List<Match>, advance: Int): List<TournamentTeam> {
        val byId = tournament.confirmedTeams.associateBy { it.teamId }
        val tables = (0 until tournament.groups).map { pointsTable(tournament, fixtures, it) }
        val qualifiers = (0 until advance).flatMap { place ->
            tables.mapNotNull { it.getOrNull(place) }.sortedWith(compareByDescending<PointsRow> { it.points }.thenByDescending { it.netRunRate })
        }
        // Re-seed by finishing place so the knockout pairs 1st against last.
        return qualifiers.mapIndexed { i, row -> byId.getValue(row.teamId).copy(seed = i + 1) }
    }

    /**
     * How many teams from each group's table go through to the playoffs: the organiser's choice, except a box
     * league, which always sends its top four to the semi-finals (it's saved with advance = 0).
     */
    fun advanceCount(tournament: Tournament): Int = when (tournament.format) {
        TournamentFormat.BOX_LEAGUE -> 4
        else -> tournament.advance
    }

    /** Pairs teams in order; with an odd count, the last sits the round out. */
    private fun pairUp(round: Int, teams: List<TournamentTeam>, stage: Stage): List<PlannedFixture> =
        teams.chunked(2).filter { it.size == 2 }.mapIndexed { i, (a, b) -> PlannedFixture(stage, round, i + 1, a.teamId, b.teamId) }

    /**
     * Unbeaten teams play each other, as do teams with one loss. If both groups have a team left over, those
     * two play each other; if only one does, that team sits the round out.
     */
    private fun doubleOutRound(round: Int, clean: List<TournamentTeam>, once: List<TournamentTeam>): List<PlannedFixture> {
        val pairs = clean.chunked(2).filter { it.size == 2 } + once.chunked(2).filter { it.size == 2 }
        val leftovers = listOfNotNull(clean.takeIf { it.size % 2 == 1 }?.last(), once.takeIf { it.size % 2 == 1 }?.last())
        val all = if (leftovers.size == 2) pairs + listOf(leftovers) else pairs
        return all.mapIndexed { i, (a, b) -> PlannedFixture(Stage.ROUND, round, i + 1, a.teamId, b.teamId) }
    }

    private fun lossCounts(tournament: Tournament, fixtures: List<Match>): Map<String, Int> =
        fixtures.filter { it.status == MatchStatus.COMPLETED }.mapNotNull { loser(tournament, it, fixtures)?.teamId }.groupingBy { it }.eachCount()

    /**
     * The team a finished knockout fixture sent through without winning it (a tie, no result or call-off
     * goes to the higher seed), so the app can say why. Null when someone won, or the fixture isn't one.
     * Pass the tournament's [fixtures] so a playoff after a league goes by league finish ([winner]).
     */
    fun throughOnSeed(tournament: Tournament, match: Match, fixtures: List<Match> = emptyList()): TournamentTeam? {
        val stage = match.fixture?.stage ?: return null
        if (tournament.format == TournamentFormat.CUSTOM || !stage.isKnockout) return null
        if (match.status != MatchStatus.COMPLETED || match.result == null || match.result.winner != null) return null
        return winner(tournament, match, fixtures)
    }

    /**
     * Who goes through: the winner, or on a tie or no result the higher seed. A playoff after a league is
     * seeded by league finish (#248), worked out from the league in [fixtures]; anything else, or a playoff
     * without its league to hand, goes by entry seed.
     */
    fun winner(tournament: Tournament, match: Match, fixtures: List<Match> = emptyList()): TournamentTeam {
        val teams = tournament.confirmedTeams.associateBy { it.teamId }
        val a = teams.getValue(match.teamA.teamId!!)
        val b = teams.getValue(match.teamB.teamId!!)
        return when (match.result?.winner) {
            TeamSide.A -> a
            TeamSide.B -> b
            null -> {
                val seeds = playoffSeedsFor(tournament, match, fixtures)
                if ((seeds[a.teamId] ?: a.seed) <= (seeds[b.teamId] ?: b.seed)) a else b
            }
        }
    }

    /** Team ID to playoff seed when [match] is a playoff after a finished league in [fixtures]; else empty. */
    private fun playoffSeedsFor(tournament: Tournament, match: Match, fixtures: List<Match>): Map<String, Int> {
        val stage = match.fixture?.stage ?: return emptyMap()
        if (stage == Stage.LEAGUE) return emptyMap()
        if (tournament.format !in setOf(TournamentFormat.ROUND_ROBIN, TournamentFormat.GROUPS_KNOCKOUT, TournamentFormat.BOX_LEAGUE)) return emptyMap()
        val advance = advanceCount(tournament)
        val league = fixtures.filter { it.fixture?.stage == Stage.LEAGUE }
        if (advance == 0 || league.isEmpty() || league.any { it.status != MatchStatus.COMPLETED }) return emptyMap()
        return playoffSeeds(tournament, fixtures, advance).associate { it.teamId to it.seed }
    }

    private fun loser(tournament: Tournament, match: Match, fixtures: List<Match>): TournamentTeam? {
        if (match.result == null) return null
        val win = winner(tournament, match, fixtures)
        val teams = tournament.confirmedTeams.associateBy { it.teamId }
        return listOfNotNull(teams[match.teamA.teamId], teams[match.teamB.teamId]).firstOrNull { it.teamId != win.teamId }
    }
}
