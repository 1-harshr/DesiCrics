-- Who a notification is about (e.g. the player asking to join a team), so deleting that account can take their
-- name out of other people's inboxes (#249). Empty when it's about nobody, or about a team.
ALTER TABLE notifications ADD COLUMN subject_uid VARCHAR(128);
CREATE INDEX notifications_subject_uid ON notifications (subject_uid);

-- Accounts deleted before now left their Looking-for replies (with their number), their posts and their
-- uploaded photos behind. Team logos they uploaded stay: they belong to the team.
DELETE FROM looking_for_responses WHERE uid IN (SELECT uid FROM users WHERE deleted_at IS NOT NULL);
DELETE FROM looking_for_responses WHERE post_id IN (
    SELECT id FROM looking_for_posts WHERE author_uid IN (SELECT uid FROM users WHERE deleted_at IS NOT NULL)
);
DELETE FROM looking_for_posts WHERE author_uid IN (SELECT uid FROM users WHERE deleted_at IS NOT NULL);
DELETE FROM images
WHERE owner_uid IN (SELECT uid FROM users WHERE deleted_at IS NOT NULL)
  AND NOT EXISTS (SELECT 1 FROM teams t WHERE t.logo_url = '/images/' || images.id);
