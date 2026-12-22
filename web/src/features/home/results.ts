import type { Match } from "@/api/types";

/**
 * The Recent results list: the feed's latest, then the ones kept from when More was first tapped (older than
 * the feed's latest, once newer results push them out of it), then the older pages. Each match once.
 */
export function recentResults(feed: Match[], kept: Match[], older: Match[]): Match[] {
  const seen = new Set<string>();
  return [...feed, ...kept, ...older].filter((match) => !seen.has(match.id) && seen.add(match.id));
}
