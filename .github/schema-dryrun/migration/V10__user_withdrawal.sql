ALTER TABLE users ADD COLUMN user_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE users ADD COLUMN withdrawn_at DATETIME(6);
-- 탈퇴 회원의 생일은 지우므로 NULL 허용. 활동 회원은 CHECK 로 계속 필수
ALTER TABLE users MODIFY COLUMN birthday DATE NULL;
ALTER TABLE users ADD CONSTRAINT ck_users_status CHECK (user_status IN ('ACTIVE', 'WITHDRAWN'));
ALTER TABLE users ADD CONSTRAINT ck_users_active_birthday CHECK (user_status <> 'ACTIVE' OR birthday IS NOT NULL);
