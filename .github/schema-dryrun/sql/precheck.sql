-- 전환 전 점검: V1 스키마에서 실행. violations 가 0 이 아니면 해당 행을 먼저 확인
SELECT 'P01 주인 없는 장바구니' AS check_name, COUNT(*) AS violations FROM cart c LEFT JOIN users u ON u.user_id = c.user_id WHERE u.user_id IS NULL
UNION ALL SELECT 'P02 role 값', COUNT(*) FROM users WHERE role NOT IN ('USER', 'ADMIN')
UNION ALL SELECT 'P03 상품 가격·재고 음수', COUNT(*) FROM product WHERE price < 0 OR stock < 0
UNION ALL SELECT 'P04 장바구니 수량 범위', COUNT(*) FROM cart_item WHERE quantity < 1 OR quantity > 999
UNION ALL SELECT 'P05 장바구니 항목 NULL', COUNT(*) FROM cart_item WHERE cart_id IS NULL OR product_id IS NULL
UNION ALL SELECT 'P06 주인 없는 주문', COUNT(*) FROM orders WHERE user_id IS NULL
UNION ALL SELECT 'P07 주문 상태 값', COUNT(*) FROM orders WHERE order_status NOT IN ('PENDING', 'PAYING', 'PAID', 'FAILED', 'CANCELING', 'CANCELED', 'EXPIRED')
UNION ALL SELECT 'P08 주문 금액 음수', COUNT(*) FROM orders WHERE total_order_price < 0
UNION ALL SELECT 'P09 주문 없는 주문 항목', COUNT(*) FROM order_item WHERE order_id IS NULL
UNION ALL SELECT 'P10 주문 항목 금액·수량', COUNT(*) FROM order_item WHERE quantity < 1 OR cur_order_item_price < 0 OR total_order_item_price <> cur_order_item_price * quantity
UNION ALL SELECT 'P11 상품 없는 상세 글', COUNT(*) FROM product_detail WHERE product_id IS NULL
UNION ALL SELECT 'P12 중복 결제 키', COUNT(*) FROM (SELECT payment_key FROM orders WHERE payment_key IS NOT NULL GROUP BY payment_key HAVING COUNT(*) > 1) d
UNION ALL SELECT 'P13 결제 키와 상태 불일치', COUNT(*) FROM orders WHERE payment_key IS NOT NULL AND order_status NOT IN ('PAID', 'CANCELING', 'CANCELED')
UNION ALL SELECT '참고 같은 상품 두 줄(V6 가 합침)', COUNT(*) FROM (SELECT cart_id, product_id FROM cart_item GROUP BY cart_id, product_id HAVING COUNT(*) > 1) d
UNION ALL SELECT '참고 지워진 상품의 주문 항목', COUNT(*) FROM order_item oi LEFT JOIN product p ON p.product_id = oi.product_id WHERE p.product_id IS NULL;
