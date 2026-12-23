CREATE TABLE notifications
(
    id                  BIGINT              NOT NULL, -- PK(Snowflake)
    event_id            BIGINT              NOT NULL, -- outbox 이벤트 id (Kafka 헤더 eventId, 중복 처리 방지)
    event_type          VARCHAR(50)         NOT NULL, -- ORDER_PAID, ORDER_STATUS_CHANGED
    payload             JSON                NOT NULL, -- 이벤트 내용
    created_at          DATETIME(6)         NOT NULL,
    updated_at          DATETIME(6)         NOT NULL,

    PRIMARY KEY (id),
    UNIQUE uk_notifications_event_id (event_id)
)   ENGINE = InnoDB
    DEFAULT CHARSET = utf8mb4;
