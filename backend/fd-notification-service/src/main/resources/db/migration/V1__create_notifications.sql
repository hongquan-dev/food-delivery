-- Initial schema of fd-notification-service, run by Flyway at startup. Column types match what Hibernate expects for
-- the Notification, NotificationRead and ProcessedEvent entities, so spring.jpa.hibernate.ddl-auto=validate passes.
-- Never edit this file once applied: Flyway checks its checksum. Change the schema with a new V2__..., V3__... file

-- One notification, sent either to every user of a role (recipient_role, e.g. all admins) or to one user
-- (recipient_user_id, a users.id of auth-service in another database, hence no foreign key); exactly one of the two.
-- IDs come from IdUtils.generate(EntityType.NOTIFICATION), never from the database, and grow with the creation time,
-- so "newest first" is "id descending". type takes the names of NotificationType, recipient_role those of UserRole
-- (common-dto-lib); a new name needs a new migration that replaces the constraint. data holds what the frontend needs
-- to write the text, never the text itself. source_event_id is the eventId of the Kafka event it was created from,
-- null if it did not come from an event
CREATE TABLE notifications
(
    id                BIGINT         NOT NULL,
    type              VARCHAR(50)    NOT NULL,
    recipient_role    VARCHAR(32),
    recipient_user_id BIGINT,
    data              JSONB          NOT NULL,
    source_event_id   UUID,
    created_at        TIMESTAMPTZ(6) NOT NULL,
    CONSTRAINT pk_notifications PRIMARY KEY (id),
    CONSTRAINT ck_notifications_one_recipient CHECK ((recipient_role IS NULL) <> (recipient_user_id IS NULL)),
    CONSTRAINT ck_notifications_type CHECK (type IN ('RESTAURANT_SUBMITTED', 'RESTAURANT_RESUBMITTED')),
    CONSTRAINT ck_notifications_recipient_role
        CHECK (recipient_role IN ('CUSTOMER', 'RESTAURANT_OWNER', 'DRIVER', 'ADMIN'))
);

-- The list of a user reads the notifications of their role and those sent to them, newest first, a page at a time
CREATE INDEX idx_notifications_role_id ON notifications (recipient_role, id DESC) WHERE recipient_role IS NOT NULL;
CREATE INDEX idx_notifications_user_id ON notifications (recipient_user_id, id DESC)
    WHERE recipient_user_id IS NOT NULL;
-- The cleanup job deletes the notifications older than the retention
CREATE INDEX idx_notifications_created_at ON notifications (created_at);

-- Read state of each user, so one admin reading a notification sent to every admin leaves it unread for the others.
-- A row means read; no row means unread. Deleted with its notification
CREATE TABLE notification_reads
(
    notification_id BIGINT         NOT NULL,
    user_id         BIGINT         NOT NULL,
    read_at         TIMESTAMPTZ(6) NOT NULL,
    CONSTRAINT pk_notification_reads PRIMARY KEY (notification_id, user_id),
    CONSTRAINT fk_notification_reads_notification FOREIGN KEY (notification_id)
        REFERENCES notifications (id) ON DELETE CASCADE
);

-- eventId of every Kafka event already handled, written in the same transaction as its notifications, so an event
-- read twice (redelivery, offset reset) creates nothing the second time. Deleted at the same age as the notifications
CREATE TABLE processed_events
(
    event_id     UUID           NOT NULL,
    processed_at TIMESTAMPTZ(6) NOT NULL,
    CONSTRAINT pk_processed_events PRIMARY KEY (event_id)
);

-- The cleanup job deletes the rows older than the retention
CREATE INDEX idx_processed_events_processed_at ON processed_events (processed_at);
