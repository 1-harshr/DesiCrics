import { describe, expect, it } from "vitest";
import { advanceCount } from "./advance";

describe("advanceCount", () => {
  it("sends a box league's top four through, though it's saved with none", () => {
    expect(advanceCount({ format: "BOX_LEAGUE", advance: 0 })).toBe(4);
  });

  it("uses the organiser's choice for other leagues", () => {
    expect(advanceCount({ format: "ROUND_ROBIN", advance: 2 })).toBe(2);
    expect(advanceCount({ format: "GROUPS_KNOCKOUT", advance: undefined })).toBe(0);
  });
});
