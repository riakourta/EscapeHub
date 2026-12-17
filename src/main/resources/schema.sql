CREATE TABLE IF NOT EXISTS team_progress (
                                             team_id           VARCHAR(64)  NOT NULL,
    room_id           INTEGER      NOT NULL,
    status            VARCHAR(20)  NOT NULL DEFAULT 'NOT_STARTED'
    CHECK (status IN ('NOT_STARTED', 'IN_PROGRESS', 'COMPLETED')),
    completed_steps   INTEGER      NOT NULL DEFAULT 0,
    total_steps       INTEGER      NOT NULL DEFAULT 3,
    unlocked_stages   TEXT         NOT NULL DEFAULT '[]',
    started_at        TIMESTAMPTZ,
    completed_at      TIMESTAMPTZ,
    duration_seconds  INTEGER,
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    PRIMARY KEY (team_id, room_id)
    );

CREATE TABLE IF NOT EXISTS team_journal_entries (
                                                    id           BIGSERIAL    PRIMARY KEY,
                                                    team_id      VARCHAR(64)  NOT NULL,
    room_id      INTEGER      NOT NULL,
    author_name  VARCHAR(100) NOT NULL,
    entry_text   TEXT         NOT NULL,
    clue_key     VARCHAR(64),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW()
    );

CREATE INDEX IF NOT EXISTS idx_journal_team_room
    ON team_journal_entries (team_id, room_id, created_at);