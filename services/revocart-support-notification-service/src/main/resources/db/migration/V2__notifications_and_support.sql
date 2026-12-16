-- Module 09: Customer notifications, support tickets and ticket messages.

CREATE TABLE notifications (
    id                  UUID PRIMARY KEY,
    user_id             UUID         NOT NULL,
    type                VARCHAR(60)  NOT NULL,
    title               VARCHAR(200) NOT NULL,
    message             TEXT         NOT NULL,
    related_entity_type VARCHAR(40),
    related_entity_id   UUID,
    is_read             BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    read_at             TIMESTAMPTZ
);

CREATE INDEX idx_notifications_user ON notifications (user_id, created_at DESC);
CREATE INDEX idx_notifications_unread ON notifications (user_id, is_read);

CREATE TABLE support_tickets (
    id               UUID PRIMARY KEY,
    ticket_reference VARCHAR(40)  NOT NULL UNIQUE,
    user_id          UUID         NOT NULL,
    subject          VARCHAR(200) NOT NULL,
    category         VARCHAR(60)  NOT NULL,
    description      TEXT         NOT NULL,
    status           VARCHAR(20)  NOT NULL CHECK (status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED')),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    resolved_at      TIMESTAMPTZ
);

CREATE INDEX idx_support_tickets_user ON support_tickets (user_id, created_at DESC);
CREATE INDEX idx_support_tickets_status ON support_tickets (status, created_at DESC);

CREATE TABLE support_ticket_messages (
    id          UUID PRIMARY KEY,
    ticket_id   UUID        NOT NULL REFERENCES support_tickets (id) ON DELETE CASCADE,
    author_id   UUID,
    author_role VARCHAR(20) NOT NULL,
    message     TEXT        NOT NULL,
    internal    BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_support_messages_ticket ON support_ticket_messages (ticket_id, created_at ASC);
