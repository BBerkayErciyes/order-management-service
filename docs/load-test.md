# Load test

Measured on 25 December 2026. These are results from one laptop, not a capacity promise.

## Setup

- AMD Ryzen 7 6800H, 16 GB RAM, Windows 11. Docker Desktop with 16 CPU threads and 7.4 GB of memory.
- App, PostgreSQL, Redis and k6 all ran on this machine and competed for the same CPU.
- Default settings of the compose file: one app instance, 10 database connections, no limits. Prometheus and Grafana were stopped.
- The runtime image was still based on Ubuntu with Temurin 17. It has since changed to Alpine with OpenJDK 17, and the test was not repeated.
- 20,000 products. 50 virtual users sent requests without a pause, 15 seconds per scenario after a 10 second warm-up.
- The whole script ran three times in a row. The runs are listed one by one because they differ.

| Scenario | What it does |
| --- | --- |
| product | `GET /api/products/{id}`, 100 different products |
| list | Products of one category, in stock, sorted by price, pages 0 to 9 |
| orders | One order for two different products, out of 100 |
| hot | One order for the same single product, from everyone |

## Results

| Scenario | Run | Requests/s | Median | p95 | p99 | Max |
| --- | --- | --- | --- | --- | --- | --- |
| product | 1 | 4290 | 9.6 ms | 27.4 ms | 39.3 ms | 81.4 ms |
| product | 2 | 4253 | 9.9 ms | 26.9 ms | 37.7 ms | 79.0 ms |
| product | 3 | 4751 | 9.0 ms | 24.2 ms | 34.0 ms | 73.1 ms |
| list | 1 | 2647 | 17.1 ms | 36.1 ms | 48.4 ms | 107.6 ms |
| list | 2 | 2543 | 17.9 ms | 37.3 ms | 49.3 ms | 99.4 ms |
| list | 3 | 2655 | 17.2 ms | 35.4 ms | 46.7 ms | 112.0 ms |
| orders | 1 | 490 | 96.5 ms | 176.4 ms | 221.3 ms | 346.7 ms |
| orders | 2 | 769 | 61.7 ms | 110.7 ms | 145.2 ms | 271.8 ms |
| orders | 3 | 760 | 38.8 ms | 196.1 ms | 311.9 ms | 2078.1 ms |
| hot | 1 | 75 | 668.9 ms | 933.1 ms | 1184.4 ms | 1577.3 ms |
| hot | 2 | 153 | 312.7 ms | 496.0 ms | 1004.2 ms | 1175.4 ms |
| hot | 3 | 368 | 132.8 ms | 196.8 ms | 243.0 ms | 409.9 ms |

No request failed in any run. Afterwards `load/check.sql` compared the stock of every product with the 52,108 orders in the database, and all of them added up.

The product scenario again without the cache (`SPRING_CACHE_TYPE=none`), after a restart of the app:

| Run | Requests/s | Median | p95 | p99 | Max |
| --- | --- | --- | --- | --- | --- |
| 1 | 2601 | 13.8 ms | 55.9 ms | 89.3 ms | 303.8 ms |
| 2 | 3965 | 10.1 ms | 30.4 ms | 43.1 ms | 121.3 ms |
| 3 | 3964 | 10.1 ms | 29.9 ms | 42.5 ms | 89.3 ms |

## What it shows

- **One popular product is the bottleneck.** Its orders wait for the same row lock, so they run one at a time. Spread over 100 products, the same machine handled two to seven times as many orders, with two products in each.
- **The cache helps less than expected.** Leaving out the first run after the restart, it is 7 to 20 percent more requests per second. Each request still loads the customer from PostgreSQL to check the token, so the cache saves one of two simple queries.
- **Orders vary a lot between runs.** The hot scenario got five times faster from the first run to the third. I did not find out why; disk writes in Docker Desktop and the JVM warming up are possible reasons. Don't read a precise number out of it.

## Run it yourself

Start the stack with the `dev` profile, then:

```bash
docker compose exec -T db psql -U orders -d ecommerce_db < load/seed.sql
docker run --rm -i --network order-management-service_default \
  -e BASE_URL=http://app:8080 grafana/k6:2.4.0 run --quiet - < load/load-test.js
docker compose exec -T db psql -U orders -d ecommerce_db < load/check.sql
```

`VUS`, `SECONDS` and `ONLY` (for example `ONLY=product,hot`) change the run. It leaves its products and orders in the database; `docker compose down -v` removes them.
