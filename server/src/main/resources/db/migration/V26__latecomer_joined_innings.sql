-- The first innings a player can bat in. A latecomer who joins after their side has batted fields from then on,
-- but doesn't reopen the innings that's over. Everyone already in a match could bat from the start.
ALTER TABLE match_players ADD COLUMN joined_innings INTEGER NOT NULL DEFAULT 1;
