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

  it("leaves the wide penalty out of the runs on a run out", () => {
    expect(ballFor(ball({ extra: "WIDE", extraRuns: 1, extraPenalty: 1, wicket: runOut })).text).toBe("W");
    expect(ballFor(ball({ extra: "WIDE", extraRuns: 2, extraPenalty: 1, wicket: runOut })).text).toBe("1W");
  });
});
