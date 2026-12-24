"""Runs the query of every Grafana panel against Prometheus and fails if one returns nothing."""
import json
import sys
import time
import urllib.parse
import urllib.request

PROMETHEUS = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:9090"
DASHBOARD = "monitoring/grafana/dashboards/order-management.json"


def has_data(expression):
    query = urllib.parse.urlencode({"query": expression.replace("$__rate_interval", "1m")})
    with urllib.request.urlopen(f"{PROMETHEUS}/api/v1/query?{query}", timeout=10) as response:
        return bool(json.load(response)["data"]["result"])


with open(DASHBOARD, encoding="utf-8") as file:
    missing = {panel["title"]: panel["targets"][0]["expr"] for panel in json.load(file)["panels"]}

# Rates need two scrapes, so allow some time
deadline = time.time() + 45
while missing and time.time() < deadline:
    missing = {title: expression for title, expression in missing.items() if not has_data(expression)}
    if missing:
        time.sleep(3)

if missing:
    sys.exit("No data for: " + ", ".join(missing))
print("All dashboard panels have data")
