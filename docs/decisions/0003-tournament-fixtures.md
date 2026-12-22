# 0003 · Tournament fixtures: ordinary matches, made a round at a time

- **Status:** Accepted
- **Date:** 2026-11-19

## Context

Phase 4 needs seven formats (knockout, round robin, groups plus knockouts, box league, double out, best of three, custom), with byes, playoffs and points tables. Fixtures also have to work with everything already built for matches: live scores, notifications, public links and stats.

## Decision

- **A fixture is a `Match`** with status `SCHEDULED`, saved teams on both sides, empty rosters, and a `FixtureInfo` (tournament, stage, round, number, group). An organiser starts it by picking both squads and the toss. From then on it's an ordinary match, scored by whoever started it.
- **`TournamentEngine` in `core` is pure.** `firstRound` runs when the organiser starts the tournament. `nextRound` runs every time a fixture finishes, and returns the next round once the current one is complete. `pointsTable` and `champion` are worked out from the fixtures. Nothing about the bracket is stored separately, so there's nothing to drift out of sync.
- **Rounds are made lazily** rather than as a full bracket up front, which keeps every format to one rule:
  - **Knockout:** byes go to the top seeds, and the stage is named by how many teams are still in.
  - **League formats:** the full league comes first (circle method), then the top `advance` from each group go into knockouts. Group winners meet runners-up. Each playoff round pairs best against worst by league finish, but two teams from the same group are kept apart wherever swapping with the nearest other pairing allows (A1 v B2 rather than A1 v A2), so nobody replays a group game first up. When the qualifiers don't make a full bracket (three groups sending two each, say), the top playoff seeds get byes into the second playoff round, as in a knockout.
  - **Double out:** each round pairs teams with the same number of losses, and a team is out after two.
  - **Best of three:** keep playing until one team has two wins.
- **The points table:** 2 points for a win, 1 for a tie. Ties on points are split by NRR, then by wins. NRR counts a side that's bowled out as having faced its full overs, so innings totals are enough and no deliveries need loading.
- **A tied knockout match sends the higher seed through**, because there's no super over yet. In a knockout that's the entry seed; in the playoffs after a league it's the playoff seed from league finish, so the team that finished higher goes through.

## Consequences

- A second server instance needs the per-tournament lock (two fixtures finishing together) moved into the database.
- Reopening a finished fixture (undoing its last ball or end, or putting a walkover back on the schedule) leaves the later rounds its result made (`TournamentEngine.madeAfter`) in place. Those whose teams a different result could change can't be started or ended until it finishes again (`TournamentEngine.waitsForReopened`, `TournamentError.EARLIER_ROUND_REOPENED`), and the fixture page says so up front; one it can't affect, such as the semi-final between two bye teams, can be played meanwhile, and if every such fixture finishes first, the round after them is made when the reopened one does. A reopened league fixture holds up all the playoffs, since its margin moves the table. When it does, the next round is worked out again: fixtures with the same teams keep their IDs and times, a fixture whose teams changed is made again in its slot with the slot's time, and any that's no longer needed goes. So a correction that ends the same way changes nothing. Once a later fixture has started, the undo is refused (`TournamentError.NEXT_ROUND_STARTED`). League fixtures are made up front, so reopening one only affects the playoffs.
