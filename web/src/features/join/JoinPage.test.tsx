import { cleanup, render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router";
import { afterEach, describe, expect, it, vi } from "vitest";
import { JoinPage } from "./JoinPage";

const renderJoin = () =>
  render(
    <MemoryRouter initialEntries={["/join/abc123"]}>
      <Routes>
        <Route path="/join/:code" element={<JoinPage />} />
      </Routes>
    </MemoryRouter>,
  );

describe("JoinPage", () => {
  afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
  });

  it("links to the Play Store on Android", () => {
    vi.stubGlobal("navigator", { userAgent: "Mozilla/5.0 (Linux; Android 15; Pixel 9) Chrome/131.0", maxTouchPoints: 5 });
    renderJoin();
    expect(screen.getByText("ABC123")).toBeTruthy();
    expect(screen.getByRole("link", { name: /Get the app/ }).getAttribute("href")).toContain("play.google.com");
    expect(screen.queryByText(/Android only/)).toBeNull();
  });

  it("says the app is Android only on an iPhone, without a Play Store link", () => {
    vi.stubGlobal("navigator", { userAgent: "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15", maxTouchPoints: 5 });
    renderJoin();
    expect(screen.queryByRole("link", { name: /Get the app/ })).toBeNull();
    expect(screen.getByText(/Android only/)).toBeTruthy();
  });
});
