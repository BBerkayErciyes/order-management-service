-- After a run: the stock that is gone has to equal the items in open orders.
SELECT count(*) AS products_that_do_not_add_up
FROM products p
LEFT JOIN (SELECT i.product_id, sum(i.quantity) AS sold
           FROM order_items i JOIN orders o ON o.id = i.order_id
           WHERE o.status NOT IN ('CANCELLED', 'EXPIRED')
           GROUP BY i.product_id) s ON s.product_id = p.id
WHERE p.name LIKE 'Load item %' AND 1000000 - p.stock_quantity <> coalesce(s.sold, 0);
