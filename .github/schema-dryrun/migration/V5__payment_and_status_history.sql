-- 결제 시도 1건(토스 paymentKey 1개)이 행 1개
CREATE TABLE payment (
    payment_id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    payment_key VARCHAR(200) NOT NULL,
    amount BIGINT NOT NULL,
    payment_status VARCHAR(20) NOT NULL,
    approved_at DATETIME(6),
    canceled_at DATETIME(6),
    cancel_reason VARCHAR(200),
    canceled_by VARCHAR(10),
    fail_code VARCHAR(50),
    fail_message VARCHAR(500),
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (payment_id),
    CONSTRAINT uk_payment_payment_key UNIQUE (payment_key),
    CONSTRAINT fk_payment_order FOREIGN KEY (order_id) REFERENCES orders (order_id),
    CONSTRAINT ck_payment_amount CHECK (amount >= 0),
    CONSTRAINT ck_payment_status CHECK (payment_status IN ('REQUESTED', 'APPROVED', 'FAILED', 'CANCELED')),
    CONSTRAINT ck_payment_canceled_by CHECK (canceled_by IN ('USER', 'ADMIN', 'SYSTEM'))
);

-- 주문 상태가 바뀔 때마다 1행 추가. 고치거나 지우지 않음
CREATE TABLE order_status_history (
    order_status_history_id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    from_status VARCHAR(20),
    to_status VARCHAR(20) NOT NULL,
    actor VARCHAR(10) NOT NULL,
    reason VARCHAR(200),
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (order_status_history_id),
    CONSTRAINT fk_order_status_history_order FOREIGN KEY (order_id) REFERENCES orders (order_id),
    CONSTRAINT ck_order_status_history_actor CHECK (actor IN ('USER', 'ADMIN', 'SYSTEM'))
);

-- 기존 결제 키 옮기기. 승인 시각은 저장한 적이 없어 비워 둠
INSERT INTO payment (order_id, payment_key, amount, payment_status, created_at, updated_at)
SELECT o.order_id, o.payment_key, o.total_order_price,
       CASE WHEN o.order_status = 'CANCELED' THEN 'CANCELED' ELSE 'APPROVED' END,
       o.created_at, o.updated_at
FROM orders o
WHERE o.payment_key IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM payment p WHERE p.payment_key = o.payment_key);
