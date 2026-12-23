CREATE TABLE customers (
    id BIGSERIAL PRIMARY KEY,
    full_name VARCHAR(255) NOT NULL,
    address VARCHAR(500),
    phone VARCHAR(50),
    CONSTRAINT customers_contact_key UNIQUE NULLS NOT DISTINCT (full_name, address, phone)
);

INSERT INTO customers (full_name, address, phone)
SELECT DISTINCT customer_full_name, customer_address, customer_phone
FROM orders;

ALTER TABLE orders ADD COLUMN customer_id BIGINT;

UPDATE orders o
SET customer_id = c.id
FROM customers c
WHERE c.full_name = o.customer_full_name
  AND c.address IS NOT DISTINCT FROM o.customer_address
  AND c.phone IS NOT DISTINCT FROM o.customer_phone;

ALTER TABLE orders
    ALTER COLUMN customer_id SET NOT NULL,
    ADD FOREIGN KEY (customer_id) REFERENCES customers(id),
    DROP COLUMN customer_full_name,
    DROP COLUMN customer_address,
    DROP COLUMN customer_phone;

CREATE INDEX orders_customer_id_idx ON orders (customer_id);

INSERT INTO products (name, price)
SELECT DISTINCT i.product_name, i.product_price
FROM order_items i
WHERE NOT EXISTS (
    SELECT 1 FROM products p
    WHERE p.name = i.product_name AND p.price = i.product_price
);

ALTER TABLE order_items ADD COLUMN product_id BIGINT;

UPDATE order_items i
SET product_id = p.id
FROM (
    SELECT name, price, MIN(id) AS id
    FROM products
    GROUP BY name, price
) p
WHERE p.name = i.product_name AND p.price = i.product_price;

ALTER TABLE order_items
    ALTER COLUMN product_id SET NOT NULL,
    ADD FOREIGN KEY (product_id) REFERENCES products(id),
    DROP COLUMN product_name,
    DROP COLUMN product_price;

CREATE INDEX order_items_product_id_idx ON order_items (product_id);
