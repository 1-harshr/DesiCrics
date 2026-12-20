import type { TournamentDetails } from "@/api/types";

/** Refreshes this often while a fixture is live, so tables and results keep up. */
const LIVE_REFRESH_MS = 30_000;
/** And this often while the tournament is under way between fixtures, so the next one going live shows up. */
const WAITING_REFRESH_MS = 60_000;

/** How often to refresh a tournament: often while a fixture is live, less while there's play still to come. */
export function refreshInterval(details: TournamentDetails | undefined): number | false {
  const fixtures = details?.fixtures ?? [];
  if (fixtures.some((m) => m.status === "IN_PROGRESS")) return LIVE_REFRESH_MS;
  const underWay = fixtures.length > 0 && (details?.championId == null || fixtures.some((m) => m.status !== "COMPLETED"));
  return underWay ? WAITING_REFRESH_MS : false;
}
