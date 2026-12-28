SELECT product_id, price, stock FROM product ORDER BY product_id;
SELECT cart_id, product_id, product_option_id, quantity FROM cart_item ORDER BY cart_id, product_id;
SELECT order_id, order_status, payment_key FROM orders WHERE payment_key IS NOT NULL ORDER BY order_id;
