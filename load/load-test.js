// Four scenarios, one after the other, each with VUS users who send requests without a pause.
// Needs the dev profile (demo login) and the data from seed.sql. See docs/load-test.md.
import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const VUS = Number(__ENV.VUS || 50);
const SECONDS = Number(__ENV.SECONDS || 15);
const WARM_UP = 10;
const NAMES = (__ENV.ONLY || 'product,list,orders,hot').split(',');

function scenario(name, start, seconds) {
  return { executor: 'constant-vus', exec: name, vus: VUS, duration: `${seconds}s`, startTime: `${start}s`, gracefulStop: '2s' };
}

const scenarios = { warmUp: scenario('warmUp', 0, WARM_UP) };
const thresholds = { checks: ['rate==1'] };
NAMES.forEach((name, i) => {
  scenarios[name] = scenario(name, WARM_UP + 3 + i * (SECONDS + 3), SECONDS);
  // Thresholds that always pass make k6 report each scenario separately
  thresholds[`http_req_duration{scenario:${name}}`] = ['max>=0'];
  thresholds[`http_reqs{scenario:${name}}`] = ['count>=0'];
});

export const options = { scenarios, thresholds, summaryTrendStats: ['med', 'p(95)', 'p(99)', 'max'] };

export function setup() {
  const json = { headers: { 'Content-Type': 'application/json' } };
  const login = http.post(`${BASE_URL}/api/auth/login`, JSON.stringify({ email: 'customer@test.com', password: '123456' }), json);
  const params = { headers: { ...json.headers, Authorization: `Bearer ${login.json('accessToken')}` } };
  const products = http.get(`${BASE_URL}/api/products?name=load%20item&size=100`, params).json('content');
  return { params, ids: products.map((p) => p.id), categoryId: products[0].category.id };
}

const pick = (list) => list[Math.floor(Math.random() * list.length)];

function read(url, data) {
  check(http.get(url, data.params), { ok: (r) => r.status === 200 });
}

function order(ids, data) {
  const items = ids.map((productId) => ({ productId, quantity: 1 }));
  check(http.post(`${BASE_URL}/api/orders`, JSON.stringify({ items }), data.params), { ok: (r) => r.status === 201 });
}

export function product(data) {
  read(`${BASE_URL}/api/products/${pick(data.ids)}`, data);
}

export function list(data) {
  read(`${BASE_URL}/api/products?categoryId=${data.categoryId}&inStock=true&sort=PRICE_ASC&page=${Math.floor(Math.random() * 10)}`, data);
}

// Two different products per order, out of 100
export function orders(data) {
  const first = Math.floor(Math.random() * data.ids.length);
  order([data.ids[first], data.ids[(first + 1) % data.ids.length]], data);
}

// Everyone wants the same product, so all orders wait for one row lock
export function hot(data) {
  order([data.ids[0]], data);
}

export function warmUp(data) {
  pick([product, list, orders])(data);
}

export function handleSummary(data) {
  const lines = ['scenario | requests/s | median ms | p95 ms | p99 ms | max ms'];
  NAMES.forEach((name) => {
    const time = data.metrics[`http_req_duration{scenario:${name}}`].values;
    const count = data.metrics[`http_reqs{scenario:${name}}`].values.count;
    lines.push([name, (count / SECONDS).toFixed(0), ...['med', 'p(95)', 'p(99)', 'max'].map((k) => time[k].toFixed(1))].join(' | '));
  });
  lines.push(`failed checks: ${data.metrics.checks.values.fails} of ${data.metrics.checks.values.fails + data.metrics.checks.values.passes}`);
  return { stdout: lines.join('\n') + '\n' };
}
