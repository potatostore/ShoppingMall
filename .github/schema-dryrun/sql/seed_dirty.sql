-- 점검 조회가 찾아야 하는 위반을 일부러 넣은 V1 데이터
INSERT INTO users (user_id, email, log_in_password, name, role, phone_number, birthday, created_at, updated_at) VALUES
 (1, 'a@example.com', 'x', '가', 'USER', '01000000001', '2000-01-01', NOW(6), NOW(6)),
 (2, 'b@example.com', 'x', '나', 'ADMIN', '01000000002', '2000-01-01', NULL, NULL),
 (3, 'c@example.com', 'x', '다', 'MANAGER', '01000000003', '2000-01-01', NOW(6), NOW(6));
INSERT INTO product (product_id, name, price, stock, created_at, updated_at) VALUES
 (1, '셔츠', 1000, 10, NOW(6), NOW(6)),
 (2, '바지', 2000, 5, NULL, NULL),
 (3, '음수', -1, -5, NOW(6), NOW(6));
INSERT INTO product_detail (detail, product_id) VALUES ('면 100', 1), ('주인 없음', NULL);
INSERT INTO cart (cart_id, user_id, total_cart_price, created_at, updated_at) VALUES
 (1, 1, 0, NOW(6), NOW(6)), (2, 2, 0, NOW(6), NOW(6)), (9, 999, 0, NOW(6), NOW(6));
INSERT INTO cart_item (cart_id, product_id, quantity, created_at, updated_at) VALUES
 (1, 1, 2, NOW(6), NOW(6)), (1, 1, 3, NOW(6), NOW(6)), (1, 2, 1, NOW(6), NOW(6)),
 (2, 1, 0, NOW(6), NOW(6)), (2, 2, 100000, NOW(6), NOW(6)),
 (NULL, 1, 1, NOW(6), NOW(6)), (2, NULL, 1, NOW(6), NOW(6)), (9, 1, 1, NOW(6), NOW(6));
INSERT INTO orders (order_id, user_id, order_uid, order_status, payment_key, total_order_price, created_at, updated_at) VALUES
 (1, 1, 100001, 'PAID', 'key-1', 1000, NOW(6), NOW(6)),
 (2, 1, 100002, 'CANCELED', 'key-2', 2000, NOW(6), NOW(6)),
 (3, NULL, 100003, 'PENDING', NULL, 1000, NOW(6), NOW(6)),
 (4, 1, 100004, 'WRONG', NULL, -100, NOW(6), NOW(6)),
 (5, 1, 100005, 'PAID', 'dup', 1000, NOW(6), NOW(6)),
 (6, 1, 100006, 'PAID', 'dup', 1000, NOW(6), NOW(6)),
 (7, 1, 100007, 'PENDING', NULL, 1000, NULL, NULL);
INSERT INTO order_item (order_id, product_id, product_name, cur_order_item_price, quantity, total_order_item_price, created_at, updated_at) VALUES
 (1, 1, '셔츠', 1000, 1, 1000, NOW(6), NOW(6)),
 (2, 2, '바지', 2000, 1, 2000, NOW(6), NOW(6)),
 (NULL, 1, '셔츠', 1000, 1, 1000, NOW(6), NOW(6)),
 (5, 1, '셔츠', 1000, 2, 1000, NOW(6), NOW(6)),
 (6, 777, '지워진 상품', 1000, 1, 1000, NOW(6), NOW(6));
INSERT INTO likes (user_id, product_id, created_at, updated_at) VALUES (1, 1, NULL, NULL);
