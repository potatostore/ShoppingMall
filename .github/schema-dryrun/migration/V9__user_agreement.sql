CREATE TABLE user_agreement (
    user_agreement_id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    terms_type VARCHAR(30) NOT NULL,
    terms_version VARCHAR(20) NOT NULL,
    agreed_at DATETIME(6) NOT NULL,
    PRIMARY KEY (user_agreement_id),
    CONSTRAINT uk_user_agreement UNIQUE (user_id, terms_type, terms_version),
    CONSTRAINT fk_user_agreement_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT ck_user_agreement_type CHECK (terms_type IN ('SERVICE', 'PRIVACY', 'AGE_14', 'MARKETING'))
);
