-- 2월 필수 아님. 화면(frontend lib/inquiry.ts)의 계약에 맞춤
CREATE TABLE inquiry (
    inquiry_id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    category VARCHAR(20) NOT NULL,
    title VARCHAR(100) NOT NULL,
    content VARCHAR(2000) NOT NULL,
    answer_content VARCHAR(2000),
    answered_at DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (inquiry_id),
    CONSTRAINT fk_inquiry_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT ck_inquiry_category CHECK (category IN ('ORDER', 'DELIVERY', 'PRODUCT', 'ACCOUNT', 'ETC'))
);
