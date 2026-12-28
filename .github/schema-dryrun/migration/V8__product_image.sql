CREATE TABLE product_image (
    product_image_id BIGINT NOT NULL AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    storage_key VARCHAR(300) NOT NULL,
    sort_order INT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (product_image_id),
    CONSTRAINT fk_product_image_product FOREIGN KEY (product_id) REFERENCES product (product_id)
);

CREATE INDEX idx_product_image_product_sort ON product_image (product_id, sort_order);
