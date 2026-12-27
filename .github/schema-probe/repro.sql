-- [임시] 스키마 상태 조회와 "DB가 막지 않는 값" 재현. mysql --force 로 실행해 오류가 나도 다음 문장을 계속 실행
-- R0. 서버 설정
SELECT VERSION(), @@global.time_zone, @@system_time_zone, @@transaction_isolation, @@character_set_server, @@collation_server;
SELECT @@sql_mode;

-- R1. 테이블 정렬 규칙
SELECT table_name, table_collation FROM information_schema.tables WHERE table_schema = DATABASE() ORDER BY table_name;

-- R2. 컬럼 타입·NULL·기본값
SELECT table_name, column_name, column_type, is_nullable, column_default, collation_name
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name <> 'flyway_schema_history'
ORDER BY table_name, ordinal_position;

-- R3. 제약 조건
SELECT table_name, constraint_name, constraint_type FROM information_schema.table_constraints
WHERE table_schema = DATABASE() AND table_name <> 'flyway_schema_history' ORDER BY table_name, constraint_type;
SELECT constraint_name, table_name, referenced_table_name, delete_rule, update_rule
FROM information_schema.referential_constraints WHERE constraint_schema = DATABASE() ORDER BY table_name;
SELECT COUNT(*) AS check_constraint_count FROM information_schema.check_constraints WHERE constraint_schema = DATABASE();

-- R4. 인덱스
SELECT table_name, index_name, non_unique, GROUP_CONCAT(column_name ORDER BY seq_in_index) AS cols
FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name <> 'flyway_schema_history'
GROUP BY table_name, index_name, non_unique ORDER BY table_name, index_name;

-- R5. 음수 가격·재고 (CHECK 없음)
UPDATE product SET price = -1, stock = -5 WHERE product_id = 1;
SELECT product_id, price, stock FROM product WHERE product_id = 1;

-- R6. 없는 상태값, 주인 없는 주문, 생성 시각 없는 주문, 음수 금액
INSERT INTO orders (order_id, user_id, order_uid, order_status, total_order_price, created_at) VALUES (900001, NULL, 900001, 'WRONG', -100, NULL);
SELECT order_id, user_id, order_status, total_order_price, created_at FROM orders WHERE order_id = 900001;

-- R6-1. created_at 이 NULL 인 PENDING 주문은 만료 대상 조회에 영원히 안 잡힘
INSERT INTO orders (order_id, user_id, order_uid, order_status, total_order_price, created_at) VALUES (900002, 1, 900002, 'PENDING', 1000, NULL);
SELECT COUNT(*) AS found_by_expiry_query FROM orders WHERE order_status IN ('PENDING', 'PAYING') AND created_at < NOW(6) + INTERVAL 1 DAY AND order_id = 900002;

-- R7. 같은 결제 키를 두 주문에 저장
UPDATE orders SET payment_key = 'dup-key' WHERE order_id IN (1, 2);
SELECT order_id, payment_key FROM orders WHERE payment_key = 'dup-key';

-- R8. 존재하지 않는 상품을 가리키는 주문 항목 (FK 없음), 주문 없는 주문 항목
INSERT INTO order_item (order_id, product_id, cur_order_item_price, quantity, total_order_item_price) VALUES (1, 999999999, 1000, -3, 12345);
INSERT INTO order_item (order_id, product_id, cur_order_item_price, quantity, total_order_item_price) VALUES (NULL, 1, 1000, 1, 1000);
SELECT order_item_id, order_id, product_id, quantity, total_order_item_price FROM order_item WHERE product_id = 999999999 OR order_id IS NULL;

-- R9. 합계 컬럼이 항목과 달라도 저장됨
UPDATE orders SET total_order_price = 1 WHERE order_id = 3;
SELECT o.order_id, o.total_order_price, SUM(i.total_order_item_price) AS item_sum
FROM orders o JOIN order_item i ON i.order_id = o.order_id WHERE o.order_id = 3 GROUP BY o.order_id;

-- R10. 장바구니: 같은 상품 두 줄, 소속 없는 줄, 상품 없는 줄, 없는 사용자의 장바구니
INSERT INTO cart_item (cart_id, product_id, quantity) VALUES (1, 1, 1), (1, 1, 1);
INSERT INTO cart_item (cart_id, product_id, quantity) VALUES (NULL, NULL, -1);
INSERT INTO cart (user_id, total_cart_price) VALUES (999999, -5);
SELECT cart_id, product_id, COUNT(*) FROM cart_item WHERE cart_id = 1 GROUP BY cart_id, product_id HAVING COUNT(*) > 1;
SELECT cart_id, user_id, total_cart_price FROM cart WHERE user_id = 999999;

-- R11. 정렬 규칙 utf8mb4_0900_ai_ci: 대소문자·악센트 무시
SELECT 'A@x.com' = 'a@x.com' AS email_case_equal, 'resume' = 'résumé' AS accent_equal, 'abc ' = 'abc' AS trailing_space_equal;

-- R12. 한글: 조합형(NFC) '한' 과 분리형(NFD) '한'
SELECT CONVERT(UNHEX('ED959C') USING utf8mb4) = CONVERT(UNHEX('E18492E185A1E186AB') USING utf8mb4) AS nfc_eq_nfd,
       CONVERT(UNHEX('ED959CEAB880') USING utf8mb4) LIKE CONCAT('%', CONVERT(UNHEX('E18492E185A1E186AB') USING utf8mb4), '%') AS nfc_like_nfd,
       '한글' LIKE '%하%' AS like_partial_syllable;

-- R13. 주문이 있는 회원, 장바구니에 담긴 상품의 삭제
DELETE FROM users WHERE user_id = 2;
DELETE FROM product WHERE product_id = 13;
