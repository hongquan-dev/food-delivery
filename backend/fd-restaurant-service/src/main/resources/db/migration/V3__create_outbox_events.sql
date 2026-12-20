-- Transactional outbox: the events of this service (e.g. RestaurantSubmittedForReview) are written here in the same
-- transaction as the data they describe, then sent to Kafka by the OutboxRelay. Rules: backend/docs/kafka-conventions.md.
-- Never edit this file once applied: Flyway checks its checksum

-- id: sending order (identity, not IdUtils: only this table needs it, and it must follow the insert order).
-- event_id: eventId of the envelope, what consumers deduplicate on. aggregate_id: ID of the object the event is about.
-- message_key: Kafka key, the aggregate ID as text. payload: the envelope as written by EventJson. headers: name ->
-- value, e.g. {"event-type": "...", "x-request-id": "..."}. published_at: null until Kafka acknowledged the message.
-- attempts / last_error: failed sends, for the relay and for whoever looks at a stuck row
CREATE TABLE outbox_events
(
    id           BIGINT GENERATED ALWAYS AS IDENTITY,
    event_id     UUID           NOT NULL,
    aggregate_id BIGINT         NOT NULL,
    event_type   VARCHAR(100)   NOT NULL,
    topic        VARCHAR(200)   NOT NULL,
    message_key  VARCHAR(100)   NOT NULL,
    payload      JSONB          NOT NULL,
    headers      JSONB          NOT NULL,
    created_at   TIMESTAMPTZ(6) NOT NULL,
    published_at TIMESTAMPTZ(6),
    attempts     INT            NOT NULL DEFAULT 0,
    last_error   VARCHAR(1000),
    CONSTRAINT pk_outbox_events PRIMARY KEY (id),
    CONSTRAINT uk_outbox_events_event_id UNIQUE (event_id),
    CONSTRAINT ck_outbox_events_attempts CHECK (attempts >= 0)
);

-- The relay only looks for rows not sent yet, in id order; sent rows are left out of the index
CREATE INDEX idx_outbox_events_unpublished ON outbox_events (id) WHERE published_at IS NULL;
