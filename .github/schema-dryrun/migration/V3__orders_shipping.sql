ALTER TABLE orders ADD COLUMN shipping_recipient_name VARCHAR(50);
ALTER TABLE orders ADD COLUMN shipping_phone_number VARCHAR(20);
ALTER TABLE orders ADD COLUMN shipping_zip_code VARCHAR(5);
ALTER TABLE orders ADD COLUMN shipping_address1 VARCHAR(200);
ALTER TABLE orders ADD COLUMN shipping_address2 VARCHAR(100);
ALTER TABLE orders ADD COLUMN shipping_delivery_request VARCHAR(100);
