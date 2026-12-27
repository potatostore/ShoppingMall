-- ShoppingMall 초기 스키마 (JPA @Entity 8개 테이블 기준)
-- 운영·로컬 DB 모두 Hibernate ddl-auto=validate와 함께 Flyway로 스키마를 관리

CREATE TABLE users (
    user_id BIGINT NOT NULL AUTO_INCREMENT,
    email VARCHAR(255) NOT NULL,
    log_in_password VARCHAR(255) NOT NULL,
    name VARCHAR(255) NOT NULL,
    role VARCHAR(255) NOT NULL,
    phone_number VARCHAR(255) NOT NULL,
    birthday DATE NOT NULL,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    PRIMARY KEY (user_id),
    CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE TABLE product (
    product_id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(255) NOT NULL,
    price BIGINT NOT NULL,
    stock BIGINT NOT NULL,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    PRIMARY KEY (product_id)
);

CREATE TABLE product_detail (
    product_detail_id BIGINT NOT NULL AUTO_INCREMENT,
    detail VARCHAR(255) NOT NULL,
    product_id BIGINT,
    PRIMARY KEY (product_detail_id),
    CONSTRAINT fk_product_detail_product FOREIGN KEY (product_id) REFERENCES product (product_id)
);

CREATE TABLE cart (
    cart_id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    total_cart_price BIGINT,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    PRIMARY KEY (cart_id),
    CONSTRAINT uk_cart_user_id UNIQUE (user_id)
);

CREATE TABLE cart_item (
    cart_item_id BIGINT NOT NULL AUTO_INCREMENT,
    cart_id BIGINT,
    product_id BIGINT,
    quantity BIGINT NOT NULL,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    PRIMARY KEY (cart_item_id),
    CONSTRAINT fk_cart_item_cart FOREIGN KEY (cart_id) REFERENCES cart (cart_id),
    CONSTRAINT fk_cart_item_product FOREIGN KEY (product_id) REFERENCES product (product_id)
);

CREATE TABLE orders (
    order_id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT,
    order_uid BIGINT NOT NULL,
    order_status VARCHAR(20) NOT NULL,
    payment_key VARCHAR(200),
    total_order_price BIGINT NOT NULL,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    PRIMARY KEY (order_id),
    CONSTRAINT uk_orders_order_uid UNIQUE (order_uid),
    CONSTRAINT fk_orders_user FOREIGN KEY (user_id) REFERENCES users (user_id)
);

CREATE INDEX idx_orders_status_created_at ON orders (order_status, created_at);
CREATE INDEX idx_orders_user_created_at ON orders (user_id, created_at);

CREATE TABLE order_item (
    order_item_id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT,
    product_id BIGINT NOT NULL,
    product_name VARCHAR(255),
    cur_order_item_price BIGINT NOT NULL,
    quantity BIGINT NOT NULL,
    total_order_item_price BIGINT NOT NULL,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    PRIMARY KEY (order_item_id),
    CONSTRAINT fk_order_item_order FOREIGN KEY (order_id) REFERENCES orders (order_id)
);

CREATE TABLE likes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_likes_user_product UNIQUE (user_id, product_id),
    CONSTRAINT fk_likes_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_likes_product FOREIGN KEY (product_id) REFERENCES product (product_id)
);
