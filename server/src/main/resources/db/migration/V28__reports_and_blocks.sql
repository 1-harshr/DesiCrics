-- Reports of people, teams, posts and directory entries, for whoever runs DesiCrics to act on.
CREATE TABLE reports (
    id           VARCHAR(36)   NOT NULL,
    reporter_uid VARCHAR(128)  NOT NULL,
    target       VARCHAR(10)   NOT NULL,
    target_id    VARCHAR(128)  NOT NULL,
    reason       VARCHAR(10)   NOT NULL,
    note         VARCHAR(1000) NOT NULL,
    created_at   BIGINT        NOT NULL,
    CONSTRAINT pk_reports PRIMARY KEY (id)
);
CREATE INDEX reports_created_at ON reports (created_at);

CREATE TABLE blocks (
    uid         VARCHAR(128) NOT NULL,
    blocked_uid VARCHAR(128) NOT NULL,
    created_at  BIGINT       NOT NULL,
    CONSTRAINT pk_blocks PRIMARY KEY (uid, blocked_uid)
);
CREATE INDEX blocks_blocked_uid ON blocks (blocked_uid);

-- Deleting an account now also removes the directory entries (with their numbers) and support messages it left.
DELETE FROM directory_entries WHERE added_by IN (SELECT uid FROM users WHERE deleted_at IS NOT NULL);
DELETE FROM support_requests WHERE uid IN (SELECT uid FROM users WHERE deleted_at IS NOT NULL);
