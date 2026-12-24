# 3. Soft delete for products

**Decision:** `DELETE /api/products/{id}` sets `active = false`. Order items also store the product name and price from the time of the order.

**Why:** Order items have a foreign key to products, so an ordered product can't be removed without losing history. Copying the name and price keeps old orders correct after a product is edited.

**Alternatives:** Refusing to delete ordered products with a 409, which leaves admins no way to take them off sale.

**Cost:** Every query for customers has to filter on `active`, and deleted rows stay in the table.
