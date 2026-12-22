import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, cleanup, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Match, TodayFeed } from "@/api/types";
import { HomePage } from "./HomePage";

const result = (n: number): Match => ({
  id: `m${n}`,
  createdBy: "",
  createdAt: n * 1000,
  teamA: { name: `Home ${n}`, players: [] },
  teamB: { name: `Away ${n}`, players: [] },
  oversPerInnings: 5,
  tossWinner: "A",
  tossDecision: "BAT",
  status: "COMPLETED",
});

describe("HomePage", () => {
  let recent: Match[];
  beforeEach(() => {
    recent = [result(3), result(2)];
    vi.stubGlobal("matchMedia", (query: string) => ({ matches: false, media: query, addEventListener() {}, removeEventListener() {} }));
    vi.stubGlobal(
      "fetch",
      vi.fn(async (url: string) => {
        if (url.includes("/public/feed")) return new Response(JSON.stringify({ live: [], upcoming: [], recent } satisfies TodayFeed));
        // Older results: m1 before m2, then nothing.
        return new Response(JSON.stringify(url.includes("id=m2") ? [result(1)] : []));
      }),
    );
  });
  afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
  });

  it("keeps older results loaded with More when a newly finished match pushes one out of the feed", async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <HomePage />
        </MemoryRouter>
      </QueryClientProvider>,
    );
    const more = await screen.findByRole("button", { name: "Load more matches" });
    act(() => more.click());
    expect(await screen.findByText("Home 1")).toBeTruthy();

    // m4 finishes; the feed's newest results are now m4 and m3, so m2 drops out of it.
    recent = [result(4), result(3)];
    await act(() => client.refetchQueries({ queryKey: ["public-feed"] }));
    await waitFor(() => expect(screen.getByText("Home 4")).toBeTruthy());
    expect(screen.getByText("Home 3")).toBeTruthy();
    expect(screen.getByText("Home 2")).toBeTruthy();
    expect(screen.getByText("Home 1")).toBeTruthy();
  });
});
