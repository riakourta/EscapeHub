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

CREATE TABLE IF NOT EXISTS mission_sessions (
                                                session_id        VARCHAR(64)  PRIMARY KEY,
    team_id           VARCHAR(64)  NOT NULL,
    room_id           INTEGER      NOT NULL,
    status            VARCHAR(20)  NOT NULL DEFAULT 'IN_PROGRESS'
    CHECK (status IN ('NOT_STARTED', 'IN_PROGRESS', 'COMPLETED', 'PAUSED')),
    completed_steps   INTEGER      NOT NULL DEFAULT 0,
    total_steps       INTEGER      NOT NULL DEFAULT 3,
    unlocked_stages   TEXT         NOT NULL DEFAULT '[]',
    started_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    last_activity_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    completed_at      TIMESTAMPTZ,
    duration_seconds  INTEGER,
    last_note_preview VARCHAR(200)
    );

CREATE INDEX IF NOT EXISTS idx_sessions_team_activity
    ON mission_sessions (team_id, last_activity_at DESC);

CREATE TABLE IF NOT EXISTS team_journal_entries (
                                                    id           BIGSERIAL    PRIMARY KEY,
                                                    team_id      VARCHAR(64)  NOT NULL,
    session_id   VARCHAR(64),
    room_id      INTEGER      NOT NULL,
    author_name  VARCHAR(100) NOT NULL,
    author_color VARCHAR(32),
    entry_text   TEXT         NOT NULL,
    clue_key     VARCHAR(128),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW()
    );

ALTER TABLE team_journal_entries
    ADD COLUMN IF NOT EXISTS session_id VARCHAR(64);

ALTER TABLE team_journal_entries
    ADD COLUMN IF NOT EXISTS author_color VARCHAR(32);

CREATE INDEX IF NOT EXISTS idx_journal_team_room
    ON team_journal_entries (team_id, room_id, created_at);

CREATE INDEX IF NOT EXISTS idx_journal_team_session
    ON team_journal_entries (team_id, session_id, id);