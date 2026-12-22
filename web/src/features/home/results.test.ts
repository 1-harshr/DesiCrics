import { describe, expect, it } from "vitest";
import type { Match } from "@/api/types";
import { recentResults } from "./results";

const match = (id: string) => ({ id }) as Match;
const ids = (matches: Match[]) => matches.map((m) => m.id);

describe("recentResults", () => {
  it("lists the feed, then older pages", () => {
    expect(ids(recentResults([match("3"), match("2")], [], [match("1")]))).toEqual(["3", "2", "1"]);
  });

  it("keeps a result a newer one pushed out of the feed, between the feed and the older pages", () => {
    const kept = [match("3"), match("2")];
    const feed = [match("4"), match("3")];
    expect(ids(recentResults(feed, kept, [match("1")]))).toEqual(["4", "3", "2", "1"]);
  });
});
