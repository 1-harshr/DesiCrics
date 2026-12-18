import { renderHook } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { useDocumentTitle } from "./useDocumentTitle";

describe("useDocumentTitle", () => {
  it("names the tab after the page, then puts the brand back", () => {
    const { unmount } = renderHook(() => useDocumentTitle("Strikers vs Royals"));
    expect(document.title).toBe("Strikers vs Royals · DesiCrics");
    unmount();
    expect(document.title).toBe("DesiCrics");
  });
});
