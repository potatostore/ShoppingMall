-- 배송지 설계 문서의 초안. 바꾼 점: created_at, updated_at 을 NOT NULL 로
CREATE TABLE address (
    address_id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    label VARCHAR(20),
    recipient_name VARCHAR(50) NOT NULL,
    phone_number VARCHAR(20) NOT NULL,
    zip_code VARCHAR(5) NOT NULL,
    address1 VARCHAR(200) NOT NULL,
    address2 VARCHAR(100),
    is_default BOOLEAN NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (address_id),
    CONSTRAINT fk_address_user FOREIGN KEY (user_id) REFERENCES users (user_id)
);

CREATE INDEX idx_address_user_id ON address (user_id);
