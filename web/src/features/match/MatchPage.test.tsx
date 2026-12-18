import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Delivery, MatchDetails } from "@/api/types";
import { MatchPage } from "./MatchPage";

class FakeSocket {
  static last: FakeSocket | null = null;
  onopen: (() => void) | null = null;
  onmessage: ((event: { data: string }) => void) | null = null;
  onclose: ((event: { code: number }) => void) | null = null;
  constructor(readonly url: string) {
    FakeSocket.last = this;
  }
  close() {}
}

const players = (prefix: string) => [1, 2, 3].map((n) => ({ id: `${prefix}${n}`, name: `${prefix}${n}` }));
const ball = (seq: number, runsOffBat: number): Delivery => ({ seq, innings: 1, strikerId: "a1", nonStrikerId: "a2", bowlerId: "b1", runsOffBat });
const details = (deliveries: Delivery[]): MatchDetails => ({
  match: {
    id: "m1",
    createdBy: "",
    createdAt: 0,
    teamA: { name: "Strikers", players: players("a") },
    teamB: { name: "Royals", players: players("b") },
    oversPerInnings: 2,
    tossWinner: "A",
    tossDecision: "BAT",
    status: "IN_PROGRESS",
  },
  deliveries,
});

describe("MatchPage", () => {
  beforeEach(() => {
    FakeSocket.last = null;
    vi.stubGlobal("WebSocket", FakeSocket);
    vi.stubGlobal("fetch", vi.fn(async () => new Response(JSON.stringify(details([])))));
    // A phone: tabs rather than columns.
    vi.stubGlobal("matchMedia", (query: string) => ({ matches: false, media: query, addEventListener() {}, removeEventListener() {} }));
  });
  afterEach(() => vi.unstubAllGlobals());

  it("opens on the Live tab when the first ball arrives while the page is open", async () => {
    render(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter initialEntries={["/m/m1"]}>
          <Routes>
            <Route path="/m/:matchId" element={<MatchPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    );
    await waitFor(() => expect(FakeSocket.last).not.toBeNull());
    expect(screen.queryByRole("tab")).toBeNull();

    act(() => {
      FakeSocket.last!.onopen?.();
      FakeSocket.last!.onmessage?.({ data: JSON.stringify(details([ball(0, 4)])) });
    });

    await waitFor(() => expect(screen.getByRole("tab", { selected: true }).textContent).toBe("Live"));
  });
});
