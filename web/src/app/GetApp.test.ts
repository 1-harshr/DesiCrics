import { describe, expect, it } from "vitest";
import { isAppleMobile } from "./GetApp";

const nav = (userAgent: string, maxTouchPoints = 0) => ({ userAgent, maxTouchPoints });

describe("isAppleMobile", () => {
  it("is true on iPhone and iPad, which can't install the Android app", () => {
    expect(isAppleMobile(nav("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15", 5))).toBe(true);
    expect(isAppleMobile(nav("Mozilla/5.0 (iPad; CPU OS 17_0 like Mac OS X)", 5))).toBe(true);
    // iPadOS asks for desktop sites as a Mac with a touch screen.
    expect(isAppleMobile(nav("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15", 5))).toBe(true);
  });

  it("is false on Android and desktops", () => {
    expect(isAppleMobile(nav("Mozilla/5.0 (Linux; Android 15; Pixel 9) Chrome/131.0", 5))).toBe(false);
    expect(isAppleMobile(nav("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15"))).toBe(false);
    expect(isAppleMobile(nav("Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0"))).toBe(false);
  });
});
