-- 비어 있던 시각 채우기 (데이터를 지우지 않음)
UPDATE users SET created_at = COALESCE(created_at, updated_at, CURRENT_TIMESTAMP(6)), updated_at = COALESCE(updated_at, created_at, CURRENT_TIMESTAMP(6)) WHERE created_at IS NULL OR updated_at IS NULL;
UPDATE product SET created_at = COALESCE(created_at, updated_at, CURRENT_TIMESTAMP(6)), updated_at = COALESCE(updated_at, created_at, CURRENT_TIMESTAMP(6)) WHERE created_at IS NULL OR updated_at IS NULL;
UPDATE cart SET created_at = COALESCE(created_at, updated_at, CURRENT_TIMESTAMP(6)), updated_at = COALESCE(updated_at, created_at, CURRENT_TIMESTAMP(6)) WHERE created_at IS NULL OR updated_at IS NULL;
UPDATE cart_item SET created_at = COALESCE(created_at, updated_at, CURRENT_TIMESTAMP(6)), updated_at = COALESCE(updated_at, created_at, CURRENT_TIMESTAMP(6)) WHERE created_at IS NULL OR updated_at IS NULL;
UPDATE orders SET created_at = COALESCE(created_at, updated_at, CURRENT_TIMESTAMP(6)), updated_at = COALESCE(updated_at, created_at, CURRENT_TIMESTAMP(6)) WHERE created_at IS NULL OR updated_at IS NULL;
UPDATE order_item SET created_at = COALESCE(created_at, updated_at, CURRENT_TIMESTAMP(6)), updated_at = COALESCE(updated_at, created_at, CURRENT_TIMESTAMP(6)) WHERE created_at IS NULL OR updated_at IS NULL;
UPDATE likes SET created_at = COALESCE(created_at, updated_at, CURRENT_TIMESTAMP(6)), updated_at = COALESCE(updated_at, created_at, CURRENT_TIMESTAMP(6)) WHERE created_at IS NULL OR updated_at IS NULL;

ALTER TABLE users MODIFY COLUMN created_at DATETIME(6) NOT NULL;
ALTER TABLE users MODIFY COLUMN updated_at DATETIME(6) NOT NULL;
ALTER TABLE product MODIFY COLUMN created_at DATETIME(6) NOT NULL;
ALTER TABLE product MODIFY COLUMN updated_at DATETIME(6) NOT NULL;
ALTER TABLE cart MODIFY COLUMN created_at DATETIME(6) NOT NULL;
ALTER TABLE cart MODIFY COLUMN updated_at DATETIME(6) NOT NULL;
ALTER TABLE cart_item MODIFY COLUMN created_at DATETIME(6) NOT NULL;
ALTER TABLE cart_item MODIFY COLUMN updated_at DATETIME(6) NOT NULL;
ALTER TABLE orders MODIFY COLUMN created_at DATETIME(6) NOT NULL;
ALTER TABLE orders MODIFY COLUMN updated_at DATETIME(6) NOT NULL;
ALTER TABLE order_item MODIFY COLUMN created_at DATETIME(6) NOT NULL;
ALTER TABLE order_item MODIFY COLUMN updated_at DATETIME(6) NOT NULL;
ALTER TABLE likes MODIFY COLUMN created_at DATETIME(6) NOT NULL;
ALTER TABLE likes MODIFY COLUMN updated_at DATETIME(6) NOT NULL;

ALTER TABLE orders MODIFY COLUMN user_id BIGINT NOT NULL;
ALTER TABLE order_item MODIFY COLUMN order_id BIGINT NOT NULL;
ALTER TABLE cart_item MODIFY COLUMN cart_id BIGINT NOT NULL;
ALTER TABLE product_detail MODIFY COLUMN product_id BIGINT NOT NULL;
ALTER TABLE product_detail MODIFY COLUMN detail VARCHAR(2000) NOT NULL;

ALTER TABLE cart ADD CONSTRAINT fk_cart_user FOREIGN KEY (user_id) REFERENCES users (user_id);

ALTER TABLE users ADD CONSTRAINT ck_users_role CHECK (role IN ('USER', 'ADMIN'));
ALTER TABLE product ADD CONSTRAINT ck_product_price CHECK (price >= 0);
ALTER TABLE product ADD CONSTRAINT ck_product_stock CHECK (stock >= 0);
ALTER TABLE cart_item ADD CONSTRAINT ck_cart_item_quantity CHECK (quantity BETWEEN 1 AND 999);
ALTER TABLE orders ADD CONSTRAINT ck_orders_status CHECK (order_status IN ('PENDING', 'PAYING', 'PAID', 'FAILED', 'CANCELING', 'CANCELED', 'EXPIRED'));
ALTER TABLE orders ADD CONSTRAINT ck_orders_total_price CHECK (total_order_price >= 0);
ALTER TABLE order_item ADD CONSTRAINT ck_order_item_quantity CHECK (quantity >= 1);
ALTER TABLE order_item ADD CONSTRAINT ck_order_item_price CHECK (cur_order_item_price >= 0);
ALTER TABLE order_item ADD CONSTRAINT ck_order_item_total CHECK (total_order_item_price = cur_order_item_price * quantity);

-- 지금 있는 쿼리의 인덱스 (이름순·가격순 목록, 아이디 찾기). EXPLAIN ANALYZE 로 잰 것만
CREATE INDEX idx_product_price ON product (price, product_id);
CREATE INDEX idx_product_name ON product (name, product_id);
CREATE INDEX idx_users_phone_name ON users (phone_number, name);
