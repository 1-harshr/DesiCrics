import type { Tournament } from "@/api/types";

/**
 * How many teams from each table go through to the playoffs, as TournamentEngine.advanceCount in core: the
 * organiser's choice, except a box league, which always sends its top four (it's saved with advance = 0).
 */
export const advanceCount = (t: Pick<Tournament, "format" | "advance">) => (t.format === "BOX_LEAGUE" ? 4 : (t.advance ?? 0));
