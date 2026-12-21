import { describe, expect, it } from "vitest";
import type { Match, MatchStatus, TournamentDetails } from "@/api/types";
import { refreshInterval } from "./refresh";

const fixture = (status: MatchStatus) => ({ status }) as Match;
const details = (statuses: MatchStatus[], championId: string | null = null) =>
  ({ tournament: { id: "t1" }, fixtures: statuses.map(fixture), championId }) as TournamentDetails;

describe("refreshInterval", () => {
  it("refreshes often while a fixture is live", () => {
    expect(refreshInterval(details(["COMPLETED", "IN_PROGRESS", "SCHEDULED"]))).toBe(30_000);
  });

  it("keeps refreshing between fixtures, so the next one going live shows up", () => {
    expect(refreshInterval(details(["COMPLETED", "SCHEDULED"]))).toBe(60_000);
    expect(refreshInterval(details(["SCHEDULED", "SCHEDULED"]))).toBe(60_000);
    // A knockout round waiting to be drawn.
    expect(refreshInterval(details(["COMPLETED", "COMPLETED"]))).toBe(60_000);
  });

  it("keeps refreshing before the fixtures are made, so they show up when the tournament starts", () => {
    expect(refreshInterval(details([]))).toBe(60_000);
    expect(refreshInterval({ tournament: { id: "t1" } } as TournamentDetails)).toBe(60_000);
  });

  it("stops once the tournament is over, or with nothing loaded", () => {
    expect(refreshInterval(details(["COMPLETED", "COMPLETED"], "team1"))).toBe(false);
    expect(refreshInterval(undefined)).toBe(false);
  });
});
