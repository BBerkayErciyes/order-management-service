"""Prints the totals of the JaCoCo report as a Markdown table."""
import csv

with open("target/site/jacoco/jacoco.csv", encoding="utf-8") as file:
    rows = list(csv.DictReader(file))

print("| Coverage | Covered | Total | % |")
print("| --- | --- | --- | --- |")
for counter in ("LINE", "BRANCH"):
    covered = sum(int(row[f"{counter}_COVERED"]) for row in rows)
    total = covered + sum(int(row[f"{counter}_MISSED"]) for row in rows)
    print(f"| {counter.capitalize()} | {covered} | {total} | {100 * covered / total:.1f} |")
