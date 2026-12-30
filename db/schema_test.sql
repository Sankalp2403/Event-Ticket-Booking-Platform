-- =====================================================================
-- Event & Ticket Booking System : full schema (MySQL 8)
-- Run order matters: parents are created before the tables that
-- reference them. bookings comes before show_seats on purpose.
-- =====================================================================

CREATE DATABASE IF NOT EXISTS event_booking_test
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;
USE event_booking_test;

-- ---------------------------------------------------------------------
-- 1. users
-- ---------------------------------------------------------------------
CREATE TABLE users (
    id                BIGINT       PRIMARY KEY AUTO_INCREMENT,
    name              VARCHAR(100) NOT NULL,
    email             VARCHAR(150) NOT NULL UNIQUE,
    password_hash     VARCHAR(255) NOT NULL,
    role              VARCHAR(20)  NOT NULL DEFAULT 'USER',   -- ADMIN, ORGANIZER, USER
    verified          BOOLEAN      NOT NULL DEFAULT FALSE,
    trusted_organizer BOOLEAN      NOT NULL DEFAULT FALSE,    -- missing from the original spec
    bio               VARCHAR(500) NULL
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 2. venues
-- ---------------------------------------------------------------------
CREATE TABLE venues (
    id        BIGINT        PRIMARY KEY AUTO_INCREMENT,
    name      VARCHAR(150)  NOT NULL,
    city      VARCHAR(100)  NOT NULL,
    address   VARCHAR(255)  NOT NULL,
    latitude  DECIMAL(10,7) NULL,
    longitude DECIMAL(10,7) NULL,
    INDEX idx_venues_city (city)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 3. seats (physical seats of a venue)
-- ---------------------------------------------------------------------
CREATE TABLE seats (
    id        BIGINT      PRIMARY KEY AUTO_INCREMENT,
    venue_id  BIGINT      NOT NULL,
    row_label VARCHAR(5)  NOT NULL,
    seat_no   INT         NOT NULL,
    category  VARCHAR(30) NOT NULL DEFAULT 'STANDARD',
    UNIQUE KEY uq_seat_position (venue_id, row_label, seat_no),
    CONSTRAINT fk_seats_venue FOREIGN KEY (venue_id) REFERENCES venues(id)
        ON DELETE CASCADE
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 4. events
-- ---------------------------------------------------------------------
CREATE TABLE events (
    id           BIGINT       PRIMARY KEY AUTO_INCREMENT,
    title        VARCHAR(200) NOT NULL,
    description  TEXT         NULL,
    category     VARCHAR(50)  NOT NULL,
    language     VARCHAR(50)  NULL,
    duration_min INT          NULL,
    INDEX idx_events_category (category)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 5. shows
-- ---------------------------------------------------------------------
CREATE TABLE shows (
    id         BIGINT      PRIMARY KEY AUTO_INCREMENT,
    event_id   BIGINT      NOT NULL,
    venue_id   BIGINT      NOT NULL,
    start_time DATETIME    NOT NULL,
    status     VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    INDEX idx_shows_start_time (start_time),
    CONSTRAINT fk_shows_event FOREIGN KEY (event_id) REFERENCES events(id),
    CONSTRAINT fk_shows_venue FOREIGN KEY (venue_id) REFERENCES venues(id)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 6. bookings
-- ---------------------------------------------------------------------
CREATE TABLE bookings (
    id           BIGINT        PRIMARY KEY AUTO_INCREMENT,
    user_id      BIGINT        NOT NULL,
    show_id      BIGINT        NOT NULL,
    total_amount DECIMAL(10,2) NOT NULL,
    status       VARCHAR(20)   NOT NULL,          -- PENDING, CONFIRMED, CANCELLED, EXPIRED
    created_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_bookings_user (user_id),
    INDEX idx_bookings_status_created (status, created_at),   -- used by the expiry job
    CONSTRAINT fk_bookings_user FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT fk_bookings_show FOREIGN KEY (show_id) REFERENCES shows(id)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 7. show_seats  (the heart of the concurrency engine)
--    UNIQUE (show_id, seat_id) means one row per seat per show.
--    version supports JPA @Version as a second safety net.
-- ---------------------------------------------------------------------
CREATE TABLE show_seats (
    id         BIGINT        PRIMARY KEY AUTO_INCREMENT,
    show_id    BIGINT        NOT NULL,
    seat_id    BIGINT        NOT NULL,
    price      DECIMAL(10,2) NOT NULL,
    status     VARCHAR(20)   NOT NULL DEFAULT 'AVAILABLE',   -- AVAILABLE, HELD, BOOKED
    held_by    BIGINT        NULL,
    held_until DATETIME      NULL,
    booking_id BIGINT        NULL,
    version    BIGINT        NOT NULL DEFAULT 0,
    UNIQUE KEY uq_show_seat (show_id, seat_id),
    INDEX idx_show_seats_show_status (show_id, status),
    INDEX idx_show_seats_held (status, held_until),          -- used by the expiry job
    CONSTRAINT fk_ss_show    FOREIGN KEY (show_id)    REFERENCES shows(id)    ON DELETE CASCADE,
    CONSTRAINT fk_ss_seat    FOREIGN KEY (seat_id)    REFERENCES seats(id),
    CONSTRAINT fk_ss_user    FOREIGN KEY (held_by)    REFERENCES users(id)    ON DELETE SET NULL,
    CONSTRAINT fk_ss_booking FOREIGN KEY (booking_id) REFERENCES bookings(id) ON DELETE SET NULL
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 8. payments (1-to-1 with bookings)
-- ---------------------------------------------------------------------
CREATE TABLE payments (
    id         BIGINT        PRIMARY KEY AUTO_INCREMENT,
    booking_id BIGINT        NOT NULL UNIQUE,
    amount     DECIMAL(10,2) NOT NULL,
    status     VARCHAR(20)   NOT NULL,            -- SUCCESS, FAILED, REFUNDED
    reference  VARCHAR(100)  NULL,
    refund_amount DECIMAL(10,2) NULL,
    CONSTRAINT fk_payments_booking FOREIGN KEY (booking_id) REFERENCES bookings(id)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 9. event_groups (squads). Not "groups": GROUPS is reserved in MySQL 8.
--    CHECKs are a last line of defence behind the atomic UPDATE.
-- ---------------------------------------------------------------------
CREATE TABLE event_groups (
    id              BIGINT       PRIMARY KEY AUTO_INCREMENT,
    show_id         BIGINT       NOT NULL,
    creator_user_id BIGINT       NOT NULL,
    title           VARCHAR(150) NOT NULL,
    description     VARCHAR(500) NULL,
    max_members     INT          NOT NULL,
    member_count    INT          NOT NULL DEFAULT 1,
    vibe_tag        VARCHAR(30)  NOT NULL,
    status          VARCHAR(20)  NOT NULL DEFAULT 'OPEN',   -- OPEN, FULL, CLOSED
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_groups_show_status (show_id, status),
    CONSTRAINT chk_group_max   CHECK (max_members BETWEEN 2 AND 8),
    CONSTRAINT chk_group_count CHECK (member_count <= max_members),
    CONSTRAINT fk_groups_show    FOREIGN KEY (show_id)         REFERENCES shows(id),
    CONSTRAINT fk_groups_creator FOREIGN KEY (creator_user_id) REFERENCES users(id)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 10. group_members
-- ---------------------------------------------------------------------
CREATE TABLE group_members (
    id        BIGINT      PRIMARY KEY AUTO_INCREMENT,
    group_id  BIGINT      NOT NULL,
    user_id   BIGINT      NOT NULL,
    status    VARCHAR(20) NOT NULL DEFAULT 'PENDING',   -- PENDING, ACCEPTED, DECLINED
    joined_at DATETIME    NULL,
    UNIQUE KEY uq_group_user (group_id, user_id),
    INDEX idx_gm_group_status (group_id, status),
    CONSTRAINT fk_gm_group FOREIGN KEY (group_id) REFERENCES event_groups(id) ON DELETE CASCADE,
    CONSTRAINT fk_gm_user  FOREIGN KEY (user_id)  REFERENCES users(id)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 11. group_messages
-- ---------------------------------------------------------------------
CREATE TABLE group_messages (
    id         BIGINT       PRIMARY KEY AUTO_INCREMENT,
    group_id   BIGINT       NOT NULL,
    sender_id  BIGINT       NOT NULL,
    text       VARCHAR(500) NOT NULL,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_msg_group_created (group_id, created_at),     -- supports ?after= polling
    CONSTRAINT fk_msg_group  FOREIGN KEY (group_id)  REFERENCES event_groups(id) ON DELETE CASCADE,
    CONSTRAINT fk_msg_sender FOREIGN KEY (sender_id) REFERENCES users(id)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 12. community_events
--     max_capacity NULL = unlimited. A CHECK on NULL passes in MySQL.
-- ---------------------------------------------------------------------
CREATE TABLE community_events (
    id                BIGINT        PRIMARY KEY AUTO_INCREMENT,
    organizer_user_id BIGINT        NOT NULL,
    title             VARCHAR(200)  NOT NULL,
    description       TEXT          NULL,
    category          VARCHAR(50)   NULL,
    tags              VARCHAR(255)  NULL,              -- comma separated for now
    latitude          DECIMAL(10,7) NOT NULL,
    longitude         DECIMAL(10,7) NOT NULL,
    location_name     VARCHAR(200)  NULL,
    start_time        DATETIME      NOT NULL,
    max_capacity      INT           NULL,
    rsvp_count        INT           NOT NULL DEFAULT 0,
    price             DECIMAL(10,2) NOT NULL DEFAULT 0,
    status            VARCHAR(20)   NOT NULL DEFAULT 'PENDING_APPROVAL',
    INDEX idx_ce_status_start (status, start_time),
    INDEX idx_ce_lat_lng (latitude, longitude),        -- bounding-box queries
    CONSTRAINT chk_ce_lat   CHECK (latitude  BETWEEN -90  AND 90),
    CONSTRAINT chk_ce_lng   CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT chk_ce_rsvp  CHECK (rsvp_count >= 0 AND (max_capacity IS NULL OR rsvp_count <= max_capacity)),
    CONSTRAINT fk_ce_organizer FOREIGN KEY (organizer_user_id) REFERENCES users(id)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 13. event_rsvps
-- ---------------------------------------------------------------------
CREATE TABLE event_rsvps (
    id                 BIGINT      PRIMARY KEY AUTO_INCREMENT,
    community_event_id BIGINT      NOT NULL,
    user_id            BIGINT      NOT NULL,
    status             VARCHAR(20) NOT NULL,           -- GOING, MAYBE, CANCELLED
    created_at         DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_rsvp_event_user (community_event_id, user_id),
    INDEX idx_rsvp_event_status (community_event_id, status),
    CONSTRAINT fk_rsvp_event FOREIGN KEY (community_event_id) REFERENCES community_events(id) ON DELETE CASCADE,
    CONSTRAINT fk_rsvp_user  FOREIGN KEY (user_id)            REFERENCES users(id)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 14. notifications
-- ---------------------------------------------------------------------
CREATE TABLE notifications (
    id         BIGINT       PRIMARY KEY AUTO_INCREMENT,
    user_id    BIGINT       NOT NULL,
    type       VARCHAR(40)  NOT NULL,
    message    VARCHAR(255) NOT NULL,
    link       VARCHAR(255) NULL,
    is_read    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_notif_user_read (user_id, is_read),
    CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 15. reports
--     target_id has NO foreign key: it points at events, squads or users
--     depending on target_type, and one FK cannot reference three tables.
-- ---------------------------------------------------------------------
CREATE TABLE reports (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    reporter_id BIGINT       NOT NULL,
    target_type VARCHAR(20)  NOT NULL,                 -- EVENT, GROUP, USER
    target_id   BIGINT       NOT NULL,
    reason      VARCHAR(500) NOT NULL,
    status      VARCHAR(20)  NOT NULL DEFAULT 'OPEN',  -- OPEN, RESOLVED
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_reports_status (status),
    CONSTRAINT fk_reports_reporter FOREIGN KEY (reporter_id) REFERENCES users(id)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 16. user_blocks
-- ---------------------------------------------------------------------
CREATE TABLE user_blocks (
    id         BIGINT PRIMARY KEY AUTO_INCREMENT,
    blocker_id BIGINT NOT NULL,
    blocked_id BIGINT NOT NULL,
    UNIQUE KEY uq_block (blocker_id, blocked_id),
    CONSTRAINT chk_no_self_block CHECK (blocker_id <> blocked_id),
    CONSTRAINT fk_block_blocker FOREIGN KEY (blocker_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_block_blocked FOREIGN KEY (blocked_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;
