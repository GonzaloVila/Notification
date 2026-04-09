-- =============================================
-- Notification Service - Additional Tables
-- (Runs alongside main-api schema)
-- =============================================

-- Notifications table
CREATE TABLE IF NOT EXISTS notifications (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    type          VARCHAR(50)   NOT NULL,
    status        VARCHAR(50)   NOT NULL DEFAULT 'PENDING',
    recipient     VARCHAR(255)  NOT NULL,
    subject       VARCHAR(500),
    payload       TEXT          NOT NULL,
    error_message VARCHAR(1000),
    retry_count   INT           NOT NULL DEFAULT 0,
    event_type    VARCHAR(100),
    event_id      VARCHAR(100),
    created_at    TIMESTAMP     DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_notifications_status (status),
    INDEX idx_notifications_type_status (type, status),
    INDEX idx_notifications_event_id (event_id)
) ENGINE = InnoDB;

-- Webhook subscriptions table
CREATE TABLE IF NOT EXISTS webhook_subscriptions (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT        NOT NULL,
    url         VARCHAR(2048) NOT NULL,
    secret      VARCHAR(255),
    event_types VARCHAR(1000) NOT NULL COMMENT 'Comma-separated list of subscribed event types',
    active      BOOLEAN       DEFAULT TRUE,
    created_at  TIMESTAMP     DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_webhook_user (user_id),
    INDEX idx_webhook_active (active)
) ENGINE = InnoDB;

-- Webhook delivery log
CREATE TABLE IF NOT EXISTS webhook_delivery_logs (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    notification_id      BIGINT       NOT NULL,
    webhook_subscription_id BIGINT    NOT NULL,
    http_status_code     INT,
    response_body        TEXT,
    error_message        VARCHAR(1000),
    duration_ms          BIGINT,
    attempted_at         TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_wdl_notification (notification_id),
    INDEX idx_wdl_subscription (webhook_subscription_id),
    CONSTRAINT fk_wdl_notification FOREIGN KEY (notification_id) REFERENCES notifications (id)
) ENGINE = InnoDB;
