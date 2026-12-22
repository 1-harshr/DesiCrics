import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, cleanup, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { TournamentDetails } from "@/api/types";
import { TournamentPage } from "./TournamentPage";

const details = (open: boolean): TournamentDetails => ({
  tournament: {
    id: "t1",
    name: "Monsoon Cup",
    format: "KNOCKOUT",
    oversPerInnings: 6,
    teamEntry: open ? "OPEN" : "ORGANISERS",
    started: false,
  },
  fixtures: [],
});

const android = { userAgent: "Mozilla/5.0 (Linux; Android 15; Pixel 9) Chrome/131.0", maxTouchPoints: 5 };

const renderPage = (client = new QueryClient({ defaultOptions: { queries: { retry: false } } })) => {
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={["/t/t1"]}>
        <Routes>
          <Route path="/t/:tournamentId" element={<TournamentPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
  return client;
};

describe("TournamentPage", () => {
  beforeEach(() => {
    vi.stubGlobal("matchMedia", (query: string) => ({ matches: false, media: query, addEventListener() {}, removeEventListener() {} }));
  });
  afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
  });

  it("warns that the scores are old when refreshing fails, and retries", async () => {
    vi.stubGlobal("navigator", android);
    const fetch = vi.fn(async () => new Response(JSON.stringify(details(false))));
    vi.stubGlobal("fetch", fetch);
    const client = renderPage();
    expect(await screen.findByText("Monsoon Cup")).toBeTruthy();
    expect(screen.queryByText(/Refreshing failed/)).toBeNull();

    fetch.mockImplementation(async () => {
      throw new TypeError("offline");
    });
    await act(() => client.refetchQueries({ queryKey: ["public-tournament", "t1"] }));
    expect(await screen.findByText(/Refreshing failed/)).toBeTruthy();
    expect(screen.getByText("Monsoon Cup")).toBeTruthy();

    fetch.mockImplementation(async () => new Response(JSON.stringify(details(false))));
    act(() => screen.getByRole("button", { name: "Try again" }).click());
    await waitFor(() => expect(screen.queryByText(/Refreshing failed/)).toBeNull());
  });
});
