import type { TournamentDetails } from "@/api/types";

/** Refreshes this often while a fixture is live, so tables and results keep up. */
const LIVE_REFRESH_MS = 30_000;
/**
 * And this often while there's play still to come: before the fixtures are made, so they show up when the
 * tournament starts, and between fixtures, so the next one going live shows up.
 */
const WAITING_REFRESH_MS = 60_000;

/** How often to refresh a tournament: often while a fixture is live, less while there's play still to come. */
export function refreshInterval(details: TournamentDetails | undefined): number | false {
  const fixtures = details?.fixtures ?? [];
  if (fixtures.some((m) => m.status === "IN_PROGRESS")) return LIVE_REFRESH_MS;
  if (details == null) return false;
  const playToCome = details.championId == null || fixtures.some((m) => m.status !== "COMPLETED");
  return playToCome ? WAITING_REFRESH_MS : false;
}
