CREATE TABLE hexterra.room_snapshot (
    room            text PRIMARY KEY,
    host_token_hash text        NOT NULL,
    snapshot        jsonb       NOT NULL,
    updated_at      timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX room_snapshot_updated_at_idx ON hexterra.room_snapshot (updated_at);
