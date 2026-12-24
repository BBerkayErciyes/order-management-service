-- Test data for the load test: 20,000 products in 20 categories.
INSERT INTO categories (name) SELECT 'Load ' || i FROM generate_series(1, 20) i ON CONFLICT DO NOTHING;
INSERT INTO products (name, price, stock_quantity, category_id)
SELECT 'Load item ' || i, 1 + i % 500, 1000000, c.id
FROM generate_series(1, 20000) i
JOIN categories c ON c.name = 'Load ' || (1 + i % 20)
WHERE NOT EXISTS (SELECT 1 FROM products WHERE name LIKE 'Load item %');
VACUUM ANALYZE products;
