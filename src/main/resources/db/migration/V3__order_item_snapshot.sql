-- Keep the product name as it was when the order was placed.
ALTER TABLE order_items ADD COLUMN product_name VARCHAR(255);
UPDATE order_items SET product_name = p.name FROM products p WHERE p.id = order_items.product_id;
ALTER TABLE order_items ALTER COLUMN product_name SET NOT NULL;

ALTER TABLE orders ALTER COLUMN order_date TYPE TIMESTAMP(6) WITH TIME ZONE;
