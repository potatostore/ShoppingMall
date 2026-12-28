-- 회원 10만, 상품 1만, 주문 100만, 주문 항목 200만. 빈 V1 DB 에 한 번 실행
SET SESSION sql_log_bin = 0;

CREATE TABLE digit (d INT NOT NULL);
INSERT INTO digit VALUES (0),(1),(2),(3),(4),(5),(6),(7),(8),(9);
CREATE TABLE seq (n INT NOT NULL PRIMARY KEY);
INSERT INTO seq
SELECT a.d + b.d * 10 + c.d * 100 + e.d * 1000 + f.d * 10000 + g.d * 100000 + 1
FROM digit a CROSS JOIN digit b CROSS JOIN digit c CROSS JOIN digit e CROSS JOIN digit f CROSS JOIN digit g;

INSERT INTO users (user_id, email, log_in_password, name, role, phone_number, birthday, created_at, updated_at)
SELECT n, CONCAT('user', n, '@example.com'), 'x', CONCAT('이름', n % 5000), 'USER',
       CONCAT('010', LPAD(n, 8, '0')), '2000-01-01', NOW(6), NOW(6) FROM seq WHERE n <= 100000;

INSERT INTO product (product_id, name, price, stock, created_at, updated_at)
SELECT n, CONCAT(ELT(1 + n % 5, '셔츠', '바지', '코트', '니트', 'Shoes'), ' ', n),
       1000 + (n * 37) % 100000, 100, NOW(6), NOW(6) FROM seq WHERE n <= 10000;

INSERT INTO product_detail (detail, product_id) SELECT CONCAT('detail ', product_id), product_id FROM product;

INSERT INTO orders (order_id, user_id, order_uid, order_status, payment_key, total_order_price, created_at, updated_at)
SELECT n, 1 + n % 100000, 1000000 + n,
       CASE WHEN n % 2000 = 7 THEN 'PAYING' WHEN n % 2000 = 9 THEN 'CANCELING'
            WHEN n % 100 < 5 THEN 'CANCELED' WHEN n % 100 < 10 THEN 'EXPIRED'
            WHEN n % 100 < 13 THEN 'FAILED' WHEN n > 999000 AND n % 2 = 0 THEN 'PENDING'
            ELSE 'PAID' END,
       NULL, 2000,
       NOW(6) - INTERVAL (1000000 - n) * 30 SECOND, NOW(6) - INTERVAL (1000000 - n) * 30 SECOND
FROM seq;
UPDATE orders SET payment_key = CONCAT('seed-pk-', order_id) WHERE order_status IN ('PAID', 'CANCELING', 'CANCELED');

INSERT INTO order_item (order_id, product_id, product_name, cur_order_item_price, quantity, total_order_item_price, created_at, updated_at)
SELECT o.order_id, 1 + (o.order_id * 7 + k.k) % 10000, 'seed', 1000, 1, 1000, o.created_at, o.created_at
FROM orders o CROSS JOIN (SELECT 1 AS k UNION ALL SELECT 2) k;

INSERT INTO cart (cart_id, user_id, total_cart_price, created_at, updated_at) SELECT user_id, user_id, 0, NOW(6), NOW(6) FROM users;
INSERT INTO cart_item (cart_id, product_id, quantity, created_at, updated_at)
SELECT c.cart_id, 1 + (c.cart_id * 11 + k.k) % 10000, 1, NOW(6), NOW(6)
FROM cart c CROSS JOIN (SELECT 1 AS k UNION ALL SELECT 2 UNION ALL SELECT 3) k;
INSERT INTO likes (user_id, product_id, created_at, updated_at)
SELECT u.user_id, 1 + (u.user_id * 13 + k.k) % 2000, NOW(6), NOW(6)
FROM users u CROSS JOIN (SELECT 1 AS k UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4) k;

DROP TABLE digit;
DROP TABLE seq;
ANALYZE TABLE users, product, product_detail, orders, order_item, cart, cart_item, likes;
SELECT order_status, COUNT(*) FROM orders GROUP BY order_status;
