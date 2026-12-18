// Tournament wording, as the app's ui/tournament/TournamentLabels.kt.
import type { FixtureInfo, TournamentFormat } from "@/api/types";
import type { StringKey, useText } from "@/i18n";

export const formatLabel: Record<TournamentFormat, StringKey> = {
  KNOCKOUT: "format_knockout",
  ROUND_ROBIN: "format_round_robin",
  GROUPS_KNOCKOUT: "format_groups_knockout",
  BOX_LEAGUE: "format_box_league",
  DOUBLE_OUT: "format_double_out",
  BEST_OF_THREE: "format_best_of_three",
  CUSTOM: "format_custom",
};

/** Groups are lettered: 0 is "A". */
export const groupName = (group: number) => String.fromCharCode(65 + group);

/** A Fixtures section's title, as the app's fixtureSectionText: "Group B · Matchday 2" or "Matchday 2" in a league, else the stage. */
export function fixtureSectionText(text: ReturnType<typeof useText>, fixture: FixtureInfo, groups: number): string {
  if (fixture.stage !== "LEAGUE") return stageText(text, fixture);
  if (groups > 1 && fixture.group != null) return text.s("fixtures_group_matchday", groupName(fixture.group), fixture.round);
  return text.s("fixtures_matchday", fixture.round);
}

/** "Group A", "Round 2", "Semi-final". */
export function stageText({ s }: ReturnType<typeof useText>, fixture: FixtureInfo): string {
  switch (fixture.stage) {
    case "LEAGUE":
      return fixture.group != null ? s("tournament_group", groupName(fixture.group)) : s("stage_league");
    case "ROUND":
      return s("stage_round", fixture.round);
    case "QUARTERFINAL":
      return s("stage_quarterfinal");
    case "SEMIFINAL":
      return s("stage_semifinal");
    case "FINAL":
      return s("stage_final");
    case "MATCH":
      return s("stage_match", fixture.round);
  }
}
