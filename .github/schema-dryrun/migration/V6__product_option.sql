CREATE TABLE product_option (
    product_option_id BIGINT NOT NULL AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    color VARCHAR(30) NOT NULL DEFAULT '',
    size VARCHAR(20) NOT NULL DEFAULT '',
    stock BIGINT NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (product_option_id),
    CONSTRAINT uk_product_option UNIQUE (product_id, color, size),
    CONSTRAINT fk_product_option_product FOREIGN KEY (product_id) REFERENCES product (product_id),
    CONSTRAINT ck_product_option_stock CHECK (stock >= 0)
);

-- 지금 상품마다 기본 옵션 1개를 만들고 재고를 옮김
INSERT INTO product_option (product_id, color, size, stock, is_active, created_at, updated_at)
SELECT p.product_id, '', 'FREE', p.stock, TRUE, p.created_at, p.updated_at
FROM product p
WHERE NOT EXISTS (SELECT 1 FROM product_option o WHERE o.product_id = p.product_id);

-- 새 코드는 product.stock 을 쓰지 않으므로 값 없이 INSERT 할 수 있게 함
ALTER TABLE product MODIFY COLUMN stock BIGINT NULL;
ALTER TABLE product ADD COLUMN product_status VARCHAR(20) NOT NULL DEFAULT 'ON_SALE';
ALTER TABLE product ADD CONSTRAINT ck_product_status CHECK (product_status IN ('ON_SALE', 'HIDDEN'));

ALTER TABLE cart_item ADD COLUMN product_option_id BIGINT;
UPDATE cart_item SET product_option_id = (SELECT o.product_option_id FROM product_option o WHERE o.product_id = cart_item.product_id AND o.color = '' AND o.size = 'FREE') WHERE product_option_id IS NULL;

-- 같은 장바구니의 같은 옵션은 수량을 합쳐 1줄로
CREATE TABLE tmp_cart_item_merge AS
SELECT MIN(cart_item_id) AS keep_id, cart_id, product_option_id, LEAST(SUM(quantity), 999) AS quantity
FROM cart_item
WHERE product_option_id IS NOT NULL
GROUP BY cart_id, product_option_id
HAVING COUNT(*) > 1;
UPDATE cart_item SET quantity = (SELECT t.quantity FROM tmp_cart_item_merge t WHERE t.keep_id = cart_item.cart_item_id) WHERE cart_item_id IN (SELECT keep_id FROM tmp_cart_item_merge);
DELETE FROM cart_item WHERE EXISTS (SELECT 1 FROM tmp_cart_item_merge t WHERE t.cart_id = cart_item.cart_id AND t.product_option_id = cart_item.product_option_id AND t.keep_id <> cart_item.cart_item_id);
DROP TABLE tmp_cart_item_merge;

ALTER TABLE cart_item ADD CONSTRAINT uk_cart_item_cart_option UNIQUE (cart_id, product_option_id);
ALTER TABLE cart_item ADD CONSTRAINT fk_cart_item_option FOREIGN KEY (product_option_id) REFERENCES product_option (product_option_id);

ALTER TABLE order_item ADD COLUMN product_option_id BIGINT;
ALTER TABLE order_item ADD COLUMN option_name VARCHAR(60);
UPDATE order_item SET product_option_id = (SELECT o.product_option_id FROM product_option o WHERE o.product_id = order_item.product_id AND o.color = '' AND o.size = 'FREE') WHERE product_option_id IS NULL;
ALTER TABLE order_item ADD CONSTRAINT fk_order_item_option FOREIGN KEY (product_option_id) REFERENCES product_option (product_option_id);
