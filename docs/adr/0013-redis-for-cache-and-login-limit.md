# 13. Redis for products and login counters

**Decision:** `GET /api/products/{id}` is cached in Redis for 60 seconds. Every change to a product, including its stock, evicts it after the commit. Failed logins are counted in Redis with small Lua scripts, so all instances share one limit. This replaces the in-memory counters of [0007](0007-login-rate-limit.md); the limits are the same.

If Redis fails, products are read from PostgreSQL and logins are counted in memory. Commands time out after 500 ms, and fail at once while there is no connection.

**Why:** Eviction after the commit keeps another request from caching the old value while the change is still open. Spring Data Redis writes and evicts in the background by default, so that is switched to immediate. A Lua script makes counting and expiry one step, so a crash can't leave a counter that never ends.

**Orders never read the cache.** They lock the product row in PostgreSQL, so a stale entry can't sell stock that isn't there.

**Alternatives:**

- Caching lists: any stock change could affect any page, so they would be stale or evicted all the time.
- An in-process cache such as Caffeine: faster, but each instance would need to hear about changes.
- Blocking logins while Redis is down: stricter, but makes Redis a requirement for using the app.

**Cost:**

- A reader that loaded a product just before a change can store the old value just after the eviction. It is wrong for up to 60 seconds.
- A Redis that hangs, instead of being down, adds up to 500 ms per command.
- Redis runs without persistence, so a restart clears the counters.
