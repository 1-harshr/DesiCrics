import { useInfiniteQuery, useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { GetAppBanner } from "@/app/GetApp";
import { api, ApiError } from "@/api/client";
import type { Match, TodayFeed } from "@/api/types";
import { CardGrid, EmptyState, ErrorBanner, ErrorState, GhostButton, Loading, Page, SectionHeader } from "@/designsystem/components";
import { CityField } from "@/features/browse/CityField";
import { useCity } from "@/features/browse/useCity";
import { MatchListCard } from "@/features/match/MatchListCard";
import { useText } from "@/i18n";
import { recentResults } from "./results";
import styles from "./HomePage.module.css";

/** Refreshes this often so live scores on the cards keep moving. */
const REFRESH_MS = 30_000;

/** Everyone's live, upcoming and recent matches, in a city or everywhere. */
export function HomePage() {
  const { s } = useText();
  const { text: city, setText: setCity, settled } = useCity();
  const place = settled.trim();
  const query = useQuery({
    queryKey: ["public-feed", place.toLowerCase()],
    queryFn: ({ signal }) => api<TodayFeed>(`/public/feed?city=${encodeURIComponent(place)}`, { signal }),
    refetchInterval: REFRESH_MS,
    placeholderData: (previous) => previous,
  });

  const feed = query.data;
  const live = feed?.live ?? [];
  const upcoming = feed?.upcoming ?? [];
  const recent = feed?.recent ?? [];

  return (
    <Page wide title={s("web_home_title")}>
      <div className={styles.filter}>
        <CityField city={city} onChange={setCity} />
      </div>
      {query.isPending ? (
        <Loading />
      ) : !feed ? (
        <ErrorState title={s("error_feed_title")} body={s("web_error_connection_body")} onRetry={() => void query.refetch()} />
      ) : (
        <>
          {query.isRefetchError && (
            <div className={styles.banner}>
              <ErrorBanner warning message={s("feed_stale")} action={{ text: s("feed_retry"), onClick: () => void query.refetch() }} />
            </div>
          )}
          {live.length + upcoming.length + recent.length === 0 ? (
            <EmptyState icon="sports_cricket" title={s("feed_empty")} body={s("web_home_empty_body")} />
          ) : (
            <>
              <Section icon="sports_cricket" title={s("home_section_live")} matches={live} />
              <Section icon="calendar_month" title={s("home_section_upcoming")} matches={upcoming} />
              {recent.length > 0 && <RecentResults key={place.toLowerCase()} first={recent} city={place} />}
            </>
          )}
        </>
      )}
      <GetAppBanner />
    </Page>
  );
}

function Section({ icon, title, matches }: { icon: "sports_cricket" | "calendar_month"; title: string; matches: Match[] }) {
  if (matches.length === 0) return null;
  return (
    <section>
      <SectionHeader icon={icon} title={title} />
      <CardGrid>
        {matches.map((m) => (
          <MatchListCard key={m.id} match={m} />
        ))}
      </CardGrid>
    </section>
  );
}

/**
 * The feed's recent results, then older ones a page at a time. The feed's results when More was first tapped
 * are kept: older pages carry on below their last one, and they stay listed when newer results push them out
 * of the refreshed feed, so what's been loaded doesn't vanish.
 */
function RecentResults({ first, city }: { first: Match[]; city: string }) {
  const { s } = useText();
  const [kept, setKept] = useState<Match[] | null>(null);
  const anchor = kept?.[kept.length - 1];
  const more = useInfiniteQuery({
    queryKey: ["public-results", city.toLowerCase(), anchor?.id ?? null],
    enabled: anchor != null,
    // Older results don't change; only More fetches another page.
    staleTime: Infinity,
    initialPageParam: anchor ?? first[first.length - 1]!,
    queryFn: ({ pageParam, signal }) =>
      api<Match[]>(`/public/matches?status=COMPLETED&city=${encodeURIComponent(city)}&before=${pageParam.createdAt}&id=${encodeURIComponent(pageParam.id)}`, { signal }),
    getNextPageParam: (last) => (last.length > 0 ? last[last.length - 1] : undefined),
  });
  const shown = recentResults(first, kept ?? [], more.data?.pages.flat() ?? []);
  const done = more.data != null && !more.hasNextPage;
  const loadMore = () => {
    if (!kept) setKept(first);
    else void (more.data ? more.fetchNextPage() : more.refetch());
  };
  return (
    <section>
      <SectionHeader icon="history" title={s("home_section_recent")} />
      <CardGrid>
        {shown.map((m) => (
          <MatchListCard key={m.id} match={m} />
        ))}
      </CardGrid>
      {more.error instanceof ApiError && (
        <div className={styles.banner}>
          <ErrorBanner message={s("web_error_connection_body")} />
        </div>
      )}
      {!done && (
        <div className={styles.more}>
          <GhostButton icon="expand_more" loading={more.isFetching} onClick={loadMore}>
            {s("feed_more")}
          </GhostButton>
        </div>
      )}
    </section>
  );
}
