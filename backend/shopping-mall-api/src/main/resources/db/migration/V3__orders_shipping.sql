-- 주문 시점 배송지 복사본. 기존 주문 때문에 모두 NULL 허용. address_id는 저장하지 않음
-- 한 문장에 변경 하나: H2 테스트와 MySQL 양쪽에서 돌리기 위함
ALTER TABLE orders ADD COLUMN shipping_recipient_name VARCHAR(50);
ALTER TABLE orders ADD COLUMN shipping_phone_number VARCHAR(20);
ALTER TABLE orders ADD COLUMN shipping_zip_code VARCHAR(5);
ALTER TABLE orders ADD COLUMN shipping_address1 VARCHAR(200);
ALTER TABLE orders ADD COLUMN shipping_address2 VARCHAR(100);
ALTER TABLE orders ADD COLUMN shipping_delivery_request VARCHAR(100);
