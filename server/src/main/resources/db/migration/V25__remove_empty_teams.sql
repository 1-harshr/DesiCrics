-- Until #22, a team's only member could leave it, leaving a team nobody can manage. Empty teams that
-- nothing else names are removed; one with matches, tournaments or posts stays.
-- LOCAL TEMPORARY works in both Postgres and H2 (tests).
CREATE LOCAL TEMPORARY TABLE empty_teams AS
SELECT t.id FROM teams t
WHERE NOT EXISTS (SELECT 1 FROM team_members m WHERE m.team_id = t.id)
  AND NOT EXISTS (SELECT 1 FROM matches x WHERE x.team_a_id = t.id OR x.team_b_id = t.id)
  AND NOT EXISTS (SELECT 1 FROM tournament_teams x WHERE x.team_id = t.id)
  AND NOT EXISTS (SELECT 1 FROM tournament_players x WHERE x.team_id = t.id)
  AND NOT EXISTS (SELECT 1 FROM tournament_squad_offers x WHERE x.team_id = t.id)
  AND NOT EXISTS (SELECT 1 FROM tournament_squad_changes x WHERE x.team_id = t.id)
  AND NOT EXISTS (SELECT 1 FROM looking_for_posts x WHERE x.team_id = t.id);

DELETE FROM follows WHERE target_type = 'TEAM' AND target_id IN (SELECT id FROM empty_teams);
DELETE FROM notifications WHERE team_id IN (SELECT id FROM empty_teams);
DELETE FROM team_join_requests WHERE team_id IN (SELECT id FROM empty_teams);
DELETE FROM teams WHERE id IN (SELECT id FROM empty_teams);

DROP TABLE empty_teams;
