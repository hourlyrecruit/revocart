-- Add administrative replay audit history and outbox administration permissions.

CREATE TABLE outbox_replay_audit (
    id UUID PRIMARY KEY,
    outbox_event_id UUID NOT NULL REFERENCES outbox_events(id),
    actor_id UUID,
    replayed_at TIMESTAMPTZ NOT NULL,
    previous_status VARCHAR(20) NOT NULL,
    new_status VARCHAR(20) NOT NULL,
    outcome VARCHAR(30) NOT NULL,
    reason TEXT,
    correlation_id VARCHAR(64)
);

CREATE INDEX idx_outbox_replay_audit_event
    ON outbox_replay_audit (outbox_event_id, replayed_at);

CREATE INDEX idx_outbox_replay_audit_actor
    ON outbox_replay_audit (actor_id, replayed_at);

CREATE INDEX idx_outbox_events_failed_lookup
    ON outbox_events (status, failed_at, created_at);

INSERT INTO permissions (id, code, module_scope, description) VALUES
    ('20000000-0000-0000-0000-000000000041', 'IDENTITY_OUTBOX_READ', 'M01', 'Read failed transactional outbox events'),
    ('20000000-0000-0000-0000-000000000042', 'IDENTITY_OUTBOX_REPLAY', 'M01', 'Replay failed transactional outbox events')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT '10000000-0000-0000-0000-000000000001', p.id
FROM permissions p
WHERE p.code IN ('IDENTITY_OUTBOX_READ', 'IDENTITY_OUTBOX_REPLAY')
ON CONFLICT (role_id, permission_id) DO NOTHING;