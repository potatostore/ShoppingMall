ALTER TABLE orders ADD COLUMN delivery_status VARCHAR(20);
ALTER TABLE orders ADD COLUMN carrier VARCHAR(30);
ALTER TABLE orders ADD COLUMN tracking_number VARCHAR(50);
ALTER TABLE orders ADD COLUMN shipped_at DATETIME(6);
ALTER TABLE orders ADD COLUMN delivered_at DATETIME(6);
ALTER TABLE orders ADD CONSTRAINT ck_orders_delivery_status CHECK (delivery_status IN ('READY', 'PREPARING', 'SHIPPING', 'DELIVERED', 'CONFIRMED'));
UPDATE orders SET delivery_status = 'READY' WHERE order_status = 'PAID' AND delivery_status IS NULL;

-- 관리자 배송 대기 목록
CREATE INDEX idx_orders_delivery_status ON orders (delivery_status, order_id);
