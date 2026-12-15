CREATE TABLE payments
(
    id                  BIGINT              NOT NULL, -- PK(Snowflake)
    order_id            BIGINT              NOT NULL, -- 주문 id
    idempotency_key     VARCHAR(64)         NOT NULL, -- UNIQUE: 같은 키로 두 번 저장되면 DB가 막음
    amount              INT                 NOT NULL, -- 결제 금액 (메뉴 합계 + 배달비, 원)
    status              VARCHAR(20)         NOT NULL, -- APPROVED, FAILED
    pg_transaction_id   VARCHAR(64)         NULL,     -- PG가 준 승인 번호, 실패면 NULL 가능
    created_at          DATETIME(6)         NOT NULL,
    updated_at          DATETIME(6)         NOT NULL,

    PRIMARY KEY (id),
    UNIQUE KEY uk_payments_idempotency_key (idempotency_key),
    INDEX idx_payments_order_id (order_id) -- 내 결제 요청 조회
)   ENGINE = InnoDB
    DEFAULT CHARSET = utf8mb4;
