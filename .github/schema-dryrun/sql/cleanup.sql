-- [데이터 삭제·변경 포함] 실제 DB 에서는 행을 하나씩 확인하고 승인받은 뒤에만 실행
DELETE ci FROM cart_item ci JOIN cart c ON c.cart_id = ci.cart_id LEFT JOIN users u ON u.user_id = c.user_id WHERE u.user_id IS NULL;
DELETE c FROM cart c LEFT JOIN users u ON u.user_id = c.user_id WHERE u.user_id IS NULL;
UPDATE users SET role = 'USER' WHERE role NOT IN ('USER', 'ADMIN');
UPDATE product SET price = 0 WHERE price < 0;
UPDATE product SET stock = 0 WHERE stock < 0;
DELETE FROM cart_item WHERE cart_id IS NULL OR product_id IS NULL OR quantity < 1;
UPDATE cart_item SET quantity = 999 WHERE quantity > 999;
DELETE FROM order_item WHERE order_id IS NULL;
DELETE oi FROM order_item oi JOIN orders o ON o.order_id = oi.order_id WHERE o.user_id IS NULL OR o.order_status NOT IN ('PENDING', 'PAYING', 'PAID', 'FAILED', 'CANCELING', 'CANCELED', 'EXPIRED');
DELETE FROM orders WHERE user_id IS NULL OR order_status NOT IN ('PENDING', 'PAYING', 'PAID', 'FAILED', 'CANCELING', 'CANCELED', 'EXPIRED');
UPDATE order_item SET total_order_item_price = cur_order_item_price * quantity WHERE total_order_item_price <> cur_order_item_price * quantity;
DELETE FROM product_detail WHERE product_id IS NULL;
UPDATE orders SET payment_key = NULL WHERE order_id = 6 AND payment_key = 'dup';
