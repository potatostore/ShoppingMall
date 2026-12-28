-- V10 뒤(옛 컬럼이 남아 있을 때) 옮긴 값이 원본과 같은지 확인. mismatch 는 모두 0 이어야 함
SELECT '재고 합 불일치' AS check_name, COUNT(*) AS mismatch FROM product p WHERE p.stock <> (SELECT COALESCE(SUM(o.stock), 0) FROM product_option o WHERE o.product_id = p.product_id)
UNION ALL SELECT '결제 키 누락', COUNT(*) FROM orders o LEFT JOIN payment p ON p.payment_key = o.payment_key AND p.order_id = o.order_id WHERE o.payment_key IS NOT NULL AND p.payment_id IS NULL
UNION ALL SELECT '옵션 없는 장바구니 항목', COUNT(*) FROM cart_item WHERE product_option_id IS NULL
UNION ALL SELECT '옵션이 다른 상품을 가리킴', COUNT(*) FROM cart_item c JOIN product_option o ON o.product_option_id = c.product_option_id WHERE o.product_id <> c.product_id
UNION ALL SELECT '결제 완료인데 배송 상태 없음', COUNT(*) FROM orders WHERE order_status = 'PAID' AND delivery_status IS NULL;

SELECT cart_id, product_id, product_option_id, quantity FROM cart_item ORDER BY cart_id, product_id;
SELECT order_id, payment_key, amount, payment_status FROM payment ORDER BY order_id;
SELECT order_item_id, product_id, product_option_id FROM order_item ORDER BY order_item_id;
