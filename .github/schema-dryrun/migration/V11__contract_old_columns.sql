-- 데이터가 사라지는 단계: 사용자 승인과 백업 뒤에 실행
ALTER TABLE cart_item MODIFY COLUMN product_option_id BIGINT NOT NULL;
ALTER TABLE cart_item DROP CONSTRAINT fk_cart_item_product;
ALTER TABLE cart_item DROP COLUMN product_id;
ALTER TABLE cart DROP COLUMN total_cart_price;
ALTER TABLE product DROP CONSTRAINT ck_product_stock;
ALTER TABLE product DROP COLUMN stock;
ALTER TABLE orders DROP COLUMN payment_key;
