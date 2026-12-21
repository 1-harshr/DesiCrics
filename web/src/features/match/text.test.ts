import { renderHook } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import type { Delivery } from "@/api/types";
import { useMatchText } from "./text";

const ball = (rest: Partial<Delivery>): Delivery => ({ seq: 0, innings: 1, strikerId: "a1", nonStrikerId: "a2", bowlerId: "b1", ...rest });
const runOut = { kind: "RUN_OUT" as const, playerOutId: "a1" };

describe("ballFor", () => {
  const { ballFor } = renderHook(() => useMatchText()).result.current;

  it("shows a plain wicket as W", () => {
    expect(ballFor(ball({ wicket: { kind: "BOWLED", playerOutId: "a1" } }))).toEqual({ kind: "Wicket", text: "W" });
  });

  it("shows the runs completed before a run out", () => {
    expect(ballFor(ball({ runsOffBat: 1, wicket: runOut })).text).toBe("1W");
  });

  it("keeps the extra on a wicket off a wide or no-ball", () => {
    expect(ballFor(ball({ extra: "WIDE", extraRuns: 1, extraPenalty: 1, wicket: { kind: "STUMPED", playerOutId: "a1" } }))).toEqual({ kind: "Wicket", text: "wdW" });
    expect(ballFor(ball({ extra: "WIDE", extraRuns: 2, extraPenalty: 1, wicket: runOut })).text).toBe("2wdW");
    expect(ballFor(ball({ extra: "NO_BALL", extraRuns: 2, extraPenalty: 1, wicket: runOut })).text).toBe("2nbW");
    expect(ballFor(ball({ extra: "LEG_BYE", extraRuns: 1, wicket: runOut })).text).toBe("1lbW");
  });
});

describe("commentaryText", () => {
  const { commentaryText } = renderHook(() => useMatchText()).result.current;
  const view = (delivery: Delivery, fielder: string | null = null) => ({ ballNumber: "0.3", delivery, striker: "Chetan", bowler: "Pavan", playerOut: "Chetan", fielder });

  it("says the extra before a wicket off it", () => {
    const stumped = ball({ extra: "WIDE", extraRuns: 1, extraPenalty: 1, wicket: { kind: "STUMPED", playerOutId: "a1" } });
    expect(commentaryText(view(stumped, "Rohit"))).toBe("Pavan to Chetan, wide, OUT! Chetan st Rohit b Pavan");
    const runOutOffNoBall = ball({ extra: "NO_BALL", extraRuns: 2, extraPenalty: 1, wicket: runOut });
    expect(commentaryText(view(runOutOffNoBall))).toBe("Pavan to Chetan, no-ball, 1 bye, then OUT! Chetan run out");
  });

  it("keeps a plain wicket as it was", () => {
    expect(commentaryText(view(ball({ runsOffBat: 1, wicket: runOut })))).toBe("Pavan to Chetan, 1 run, then OUT! Chetan run out");
  });
});
