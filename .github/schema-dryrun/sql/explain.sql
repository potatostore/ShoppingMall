-- 배송 상태 분포를 운영에 가깝게: 오래된 주문은 배송 완료, 최근 것만 배송 대기
UPDATE orders SET delivery_status = 'DELIVERED' WHERE delivery_status = 'READY' AND order_id <= 995000;
ANALYZE TABLE orders, order_item, product, product_option, users;

SELECT '== Q01 내 주문 목록 (지금 인덱스)' AS q;
EXPLAIN ANALYZE SELECT * FROM orders WHERE user_id = 123 ORDER BY created_at DESC;
SELECT '== Q02 만료 대상 (지금 인덱스)' AS q;
EXPLAIN ANALYZE SELECT order_id FROM orders WHERE order_status IN ('PENDING', 'PAYING') AND created_at < NOW() - INTERVAL 30 MINUTE ORDER BY order_id LIMIT 100;
SELECT '== Q03 관리자 주문 목록 OFFSET 50만' AS q;
EXPLAIN ANALYZE SELECT * FROM orders ORDER BY order_id DESC LIMIT 20 OFFSET 500000;
SELECT '== Q04 관리자 주문 목록 커서' AS q;
EXPLAIN ANALYZE SELECT * FROM orders WHERE order_id < 500000 ORDER BY order_id DESC LIMIT 20;
SELECT '== Q05 관리자 주문 개수' AS q;
EXPLAIN ANALYZE SELECT COUNT(*) FROM orders;
SELECT '== Q06 배송 대기 목록 (인덱스 전)' AS q;
EXPLAIN ANALYZE SELECT order_id, user_id, created_at FROM orders WHERE delivery_status = 'READY' ORDER BY order_id LIMIT 20;
CREATE INDEX idx_probe_delivery ON orders (delivery_status, order_id);
ANALYZE TABLE orders;
SELECT '== Q06 배송 대기 목록 (delivery_status, order_id 인덱스 후)' AS q;
EXPLAIN ANALYZE SELECT order_id, user_id, created_at FROM orders WHERE delivery_status = 'READY' ORDER BY order_id LIMIT 20;

SELECT '== Q07 가격순 1쪽 (인덱스 전)' AS q;
EXPLAIN ANALYZE SELECT * FROM product WHERE product_status = 'ON_SALE' ORDER BY price, product_id LIMIT 20;
SELECT '== Q08 이름순 1쪽 (인덱스 전)' AS q;
EXPLAIN ANALYZE SELECT * FROM product WHERE product_status = 'ON_SALE' ORDER BY name, product_id LIMIT 20;
SELECT '== Q09 가격순 400쪽 (인덱스 전)' AS q;
EXPLAIN ANALYZE SELECT * FROM product WHERE product_status = 'ON_SALE' ORDER BY price, product_id LIMIT 20 OFFSET 8000;
CREATE INDEX idx_probe_price ON product (price, product_id);
CREATE INDEX idx_probe_name ON product (name, product_id);
ANALYZE TABLE product;
SELECT '== Q07 가격순 1쪽 (인덱스 후)' AS q;
EXPLAIN ANALYZE SELECT * FROM product WHERE product_status = 'ON_SALE' ORDER BY price, product_id LIMIT 20;
SELECT '== Q08 이름순 1쪽 (인덱스 후)' AS q;
EXPLAIN ANALYZE SELECT * FROM product WHERE product_status = 'ON_SALE' ORDER BY name, product_id LIMIT 20;
SELECT '== Q09 가격순 400쪽 (인덱스 후)' AS q;
EXPLAIN ANALYZE SELECT * FROM product WHERE product_status = 'ON_SALE' ORDER BY price, product_id LIMIT 20 OFFSET 8000;
SELECT '== Q10 가격순 커서 (인덱스 후)' AS q;
EXPLAIN ANALYZE SELECT * FROM product WHERE product_status = 'ON_SALE' AND (price > 50000 OR (price = 50000 AND product_id > 100)) ORDER BY price, product_id LIMIT 20;
SELECT '== Q11 상품 개수' AS q;
EXPLAIN ANALYZE SELECT COUNT(*) FROM product WHERE product_status = 'ON_SALE';
SELECT '== Q12 이름 부분 검색 (드문 단어)' AS q;
EXPLAIN ANALYZE SELECT * FROM product WHERE product_status = 'ON_SALE' AND LOWER(name) LIKE '%없는단어%' ORDER BY product_id DESC LIMIT 20;

SELECT '== Q13 아이디 찾기 (인덱스 전)' AS q;
EXPLAIN ANALYZE SELECT * FROM users WHERE name = '이름1' AND phone_number = '01000000001';
CREATE INDEX idx_probe_find_id ON users (phone_number, name);
ANALYZE TABLE users;
SELECT '== Q13 아이디 찾기 (phone_number, name 인덱스 후)' AS q;
EXPLAIN ANALYZE SELECT * FROM users WHERE name = '이름1' AND phone_number = '01000000001';

SELECT '== Q14 상품 20개의 옵션 재고' AS q;
EXPLAIN ANALYZE SELECT product_id, SUM(stock) FROM product_option WHERE product_id IN (1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20) AND is_active = TRUE GROUP BY product_id;
SELECT '== Q15 결제 전 주문이 잡아 둔 수량 (Redis 재구축용)' AS q;
EXPLAIN ANALYZE SELECT oi.product_option_id, SUM(oi.quantity) FROM orders o JOIN order_item oi ON oi.order_id = o.order_id WHERE o.order_status IN ('PENDING', 'PAYING') GROUP BY oi.product_option_id;
