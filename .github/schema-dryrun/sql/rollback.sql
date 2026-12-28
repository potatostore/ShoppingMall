-- V11(옛 컬럼 제거) 되돌리기: 값은 새 테이블에서 다시 만든다
ALTER TABLE product ADD COLUMN stock BIGINT;
UPDATE product SET stock = (SELECT COALESCE(SUM(o.stock), 0) FROM product_option o WHERE o.product_id = product.product_id);
ALTER TABLE cart_item MODIFY COLUMN product_option_id BIGINT NULL;
ALTER TABLE cart_item ADD COLUMN product_id BIGINT;
UPDATE cart_item SET product_id = (SELECT o.product_id FROM product_option o WHERE o.product_option_id = cart_item.product_option_id);
ALTER TABLE cart_item ADD CONSTRAINT fk_cart_item_product FOREIGN KEY (product_id) REFERENCES product (product_id);
ALTER TABLE cart ADD COLUMN total_cart_price BIGINT;
ALTER TABLE orders ADD COLUMN payment_key VARCHAR(200);
UPDATE orders SET payment_key = (SELECT p.payment_key FROM payment p WHERE p.order_id = orders.order_id AND p.payment_status IN ('APPROVED', 'CANCELED') ORDER BY p.payment_id DESC LIMIT 1);
-- V6(옵션) 코드를 되돌릴 때: 옛 코드의 상품 삭제가 막히지 않게
ALTER TABLE product_option DROP CONSTRAINT fk_product_option_product;
-- V4(제약) 코드를 되돌릴 때: 옛 탈퇴 코드는 장바구니를 남긴다
ALTER TABLE cart DROP CONSTRAINT fk_cart_user;
