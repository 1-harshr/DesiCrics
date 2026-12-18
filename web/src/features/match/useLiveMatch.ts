import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useMemo, useState } from "react";
import { api, socketUrl } from "@/api/client";
import type { MatchDetails } from "@/api/types";
import { scorecard } from "@/core";

/** Polls this often while the live socket is down, as the app does. */
const POLL_MS = 15_000;
const MAX_BACKOFF_MS = 30_000;
/** The server closes with this when the match doesn't exist; there's no point reconnecting. */
const POLICY_VIOLATION = 1008;

/**
 * A match that keeps itself up to date: loaded once, then every change arrives over the public live feed as a
 * whole scorecard. If the socket drops it reconnects with backoff and polls in the meantime.
 *
 * A match already finished when the page opens is just loaded. One the page has seen before its result keeps
 * following after it, because the scorer can still undo the last ball or a walkover and carry on.
 */
export function useLiveMatch(matchId: string) {
  const queryClient = useQueryClient();
  const [connected, setConnected] = useState(false);
  // A socket that opened and then dropped, or never opened; not the first moments of connecting.
  const [dropped, setDropped] = useState(false);
  // The match this page has seen not yet finished, so it keeps following it after the result.
  const [followedId, setFollowedId] = useState<string | null>(null);
  const following = followedId === matchId;
  const query = useQuery({
    queryKey: ["public-match", matchId],
    queryFn: ({ signal }) => api<MatchDetails>(`/public/matches/${encodeURIComponent(matchId)}`, { signal }),
    refetchInterval: !connected && following ? POLL_MS : false,
  });

  if (query.data && query.data.match.status !== "COMPLETED" && !following) setFollowedId(matchId);

  useEffect(() => {
    if (!following) return;
    let socket: WebSocket | null = null;
    let retry: ReturnType<typeof setTimeout> | undefined;
    let attempt = 0;
    let stopped = false;

    const open = () => {
      socket = new WebSocket(socketUrl(`/public/matches/${encodeURIComponent(matchId)}/live`));
      socket.onopen = () => {
        attempt = 0;
        setConnected(true);
        setDropped(false);
      };
      socket.onmessage = (event) => {
        queryClient.setQueryData(["public-match", matchId], JSON.parse(event.data as string) as MatchDetails);
      };
      socket.onclose = (event) => {
        setConnected(false);
        if (stopped || event.code === POLICY_VIOLATION) return;
        setDropped(true);
        attempt += 1;
        retry = setTimeout(open, Math.min(MAX_BACKOFF_MS, 1000 * 2 ** attempt));
      };
    };
    open();

    return () => {
      stopped = true;
      clearTimeout(retry);
      socket?.close();
      setConnected(false);
    };
  }, [matchId, following, queryClient]);

  const card = useMemo(() => (query.data ? scorecard(query.data) : null), [query.data]);

  return {
    details: query.data,
    scorecard: card,
    isLoading: query.isPending,
    error: query.error,
    /** Showing an old score because the latest refresh failed. */
    isStale: query.data != null && query.isRefetchError,
    /** The live feed is down and being retried; the score still refreshes by polling. */
    reconnecting: dropped && !connected,
    retry: () => void query.refetch(),
  };
}
