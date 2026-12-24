# 11. Fixed sort options and an index for each

**Decision:** Products can be filtered by category, name, price range and stock, and sorted by one of five fixed options. There is a partial index (`WHERE active`) for each sort, one for category plus price, and a trigram index for searching inside names. A product has at most one category.

**Why:** Free sorting by any column would allow slow queries that no index covers. A test loads 20,000 products and checks that PostgreSQL uses the indexes.

**Alternatives:**

- Many categories per product: needs a join table and a join in every filtered list. Nothing here needs it yet.
- PostgreSQL full text search: finds whole words with ranking, but not parts of a word, which the search already supported.
- Keyset pagination: stays fast on deep pages, but clients can't jump to a page. Offsets are fine at this size.

**Cost:**

- Five extra indexes make product writes slower, including stock changes in some cases.
- Combinations such as category sorted by name still sort in memory.
- Searches shorter than three characters can't use the trigram index.
- The `pg_trgm` extension has to be available in PostgreSQL.
