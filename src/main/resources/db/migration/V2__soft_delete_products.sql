-- Orders point at products, so a deleted product is hidden instead of removed.
ALTER TABLE products ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
