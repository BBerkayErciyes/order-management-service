# Load test

Measured on 25 December 2026. These are results from one laptop, not a capacity promise.

## Setup

- AMD Ryzen 7 6800H, 16 GB RAM, Windows 11. Docker Desktop with 16 CPU threads and 7.4 GB of memory.
- App, PostgreSQL, Redis and k6 all ran on this machine and competed for the same CPU.
- Default settings of the compose file: one app instance, 10 database connections, no limits. Prometheus and Grafana were stopped.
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
| product | 1 | 2181 | 17.3 ms | 46.6 ms | 95.2 ms | 1062.7 ms |
| product | 2 | 3971 | 10.7 ms | 28.8 ms | 40.4 ms | 96.7 ms |
| product | 3 | 3123 | 9.7 ms | 26.1 ms | 37.9 ms | 3385.1 ms |
| list | 1 | 1064 | 40.3 ms | 99.8 ms | 181.4 ms | 428.0 ms |
| list | 2 | 2131 | 21.3 ms | 44.7 ms | 59.4 ms | 153.2 ms |
| list | 3 | 2611 | 17.3 ms | 36.1 ms | 48.8 ms | 173.6 ms |
| orders | 1 | 459 | 95.9 ms | 218.8 ms | 302.7 ms | 501.6 ms |
| orders | 2 | 994 | 48.1 ms | 85.5 ms | 105.7 ms | 158.2 ms |
| orders | 3 | 567 | 79.7 ms | 158.4 ms | 240.4 ms | 431.8 ms |
| hot | 1 | 226 | 216.4 ms | 321.0 ms | 392.9 ms | 577.0 ms |
| hot | 2 | 236 | 203.5 ms | 346.3 ms | 857.4 ms | 1402.8 ms |
| hot | 3 | 175 | 281.3 ms | 448.0 ms | 541.3 ms | 659.5 ms |

No request failed in any run. Afterwards `load/check.sql` compared the stock of every product with the 48,505 orders in the database, and all of them added up.

The product scenario again without the cache (`SPRING_CACHE_TYPE=none`), after a restart of the app:

| Run | Requests/s | Median | p95 | p99 | Max |
| --- | --- | --- | --- | --- | --- |
| 1 | 1684 | 23.5 ms | 70.1 ms | 98.5 ms | 190.9 ms |
| 2 | 2788 | 14.1 ms | 42.9 ms | 60.3 ms | 143.2 ms |
| 3 | 3649 | 11.0 ms | 33.2 ms | 47.0 ms | 94.0 ms |

## What it shows

- **One popular product is the bottleneck.** Its orders wait for the same row lock, so they run one at a time. Spread over 100 products, the same machine handled two to four times as many orders, with two products in each.
- **The cache made no clear difference here.** With it, product reads reached 2181 to 3971 requests per second, without it 1684 to 3649. The ranges overlap. Each request still loads the customer from PostgreSQL to check the token, so the cache saves only one of two simple queries, and PostgreSQL is on the same machine.
- **Runs differ by up to a factor of two and more.** Everything shares one laptop, and the first run after a start is slower while the JVM warms up. An earlier build measured the same day had 4253 to 4751 product reads per second and 75 to 368 orders for the hot product. Treat the numbers as an order of magnitude.

## Run it yourself

Start the stack with the `dev` profile, then:

```bash
docker compose exec -T db psql -U orders -d ecommerce_db < load/seed.sql
docker run --rm -i --network order-management-service_default \
  -e BASE_URL=http://app:8080 grafana/k6:2.4.0 run --quiet - < load/load-test.js
docker compose exec -T db psql -U orders -d ecommerce_db < load/check.sql
```

`VUS`, `SECONDS` and `ONLY` (for example `ONLY=product,hot`) change the run. It leaves its products and orders in the database; `docker compose down -v` removes them.
