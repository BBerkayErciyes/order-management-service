# 7. Login rate limit in memory

> The counters moved to Redis in [0013](0013-redis-for-cache-and-login-limit.md). Memory is now the fallback. The limits below still apply.

**Decision:** At most 5 failed logins per email and address, and 50 per address over all emails, in 15 minutes. After that the answer is 429 with `Retry-After`. The counters live in a map in the application.

**Why:** It needs no extra service. Counting per email and address, not per email alone, means a stranger can't lock someone out of their own account. Attempts are counted before the password check, so parallel requests can't get past the limit.

**Alternatives:**

- Redis or a library such as Bucket4j: worth it with several instances, too much for one.
- Counters in PostgreSQL: shared and permanent, but adds writes to every login attempt.

**Cost:**

- Each instance counts on its own, and a restart clears the counters.
- Guessing one account from many addresses is not stopped.
- The address is the direct peer. Behind a reverse proxy, all clients share one address until `server.forward-headers-strategy` is set. It is off by default because clients could otherwise fake the header.
