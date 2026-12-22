CREATE TABLE outbox_events
(
    id                  BIGINT              NOT NULL, -- PK(Snowflake)
    aggregate_id        BIGINT              NOT NULL, -- 어떤 주문의 이벤트인지 (orderId, Kafka 키로 씀)
    event_type          VARCHAR(50)         NOT NULL, -- ORDER_PAID, ORDER_STATUS_CHANGED
    payload             JSON                NOT NULL, -- 이벤트 내용
    status              VARCHAR(20)         NOT NULL, -- PENDING, SENT
    sent_at             DATETIME(6)         NULL,     -- Kafka로 보낸 시각
    created_at          DATETIME(6)         NOT NULL,
    updated_at          DATETIME(6)         NOT NULL,

    PRIMARY KEY (id),
    INDEX idx_outbox_events_status_id (status, id)
)   ENGINE = InnoDB
    DEFAULT CHARSET = utf8mb4;
