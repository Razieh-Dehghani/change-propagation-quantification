#!/usr/bin/env python3
"""Recomputes the Spearman rank correlations of the redundancy analysis (EQ3).

Reads results/metric-values.csv and prints the correlation for every candidate
pair reported in the paper. Uses only the Python standard library.

Usage: python3 analysis/redundancy.py
"""
import csv
import math
from pathlib import Path

VALUES = Path(__file__).resolve().parent.parent / "results" / "metric-values.csv"

# Candidate pairs of the paper. Propagation metrics are compared over the eleven
# propagation runs (all columns except S4), merge metrics over the six merge attempts.
PAIRS = [
    ("FCS", "ECS"),
    ("ECC", "IS"),
    ("IS", "ECOC"),
    ("ECS", "ECOC"),
    ("OCC_original", "OCC_consequential"),
    ("MOSR", "BMSR"),
    ("MOSR", "CD"),
    ("CPS", "CVC"),
]


def ranks(values):
    """Average ranks (ties share the mean of their positions)."""
    order = sorted(range(len(values)), key=lambda i: values[i])
    result = [0.0] * len(values)
    i = 0
    while i < len(order):
        j = i
        while j + 1 < len(order) and values[order[j + 1]] == values[order[i]]:
            j += 1
        for k in range(i, j + 1):
            result[order[k]] = (i + j) / 2 + 1
        i = j + 1
    return result


def pearson(x, y):
    mx, my = sum(x) / len(x), sum(y) / len(y)
    sxy = sum((a - mx) * (b - my) for a, b in zip(x, y))
    sxx = sum((a - mx) ** 2 for a in x)
    syy = sum((b - my) ** 2 for b in y)
    if sxx == 0 or syy == 0:
        return float("nan")
    return sxy / math.sqrt(sxx * syy)


def spearman(x, y):
    return pearson(ranks(x), ranks(y))


def main():
    with VALUES.open(newline="") as f:
        rows = {row["metric"]: row for row in csv.DictReader(f)}
    print(f"{'pair':<36}{'n':>3}{'rho':>8}")
    for a, b in PAIRS:
        columns = [c for c in rows[a] if c != "metric" and rows[a][c] != "" and rows[b][c] != ""]
        if a not in ("CPS", "CVC"):
            columns = [c for c in columns if c != "S4"]
        x = [float(rows[a][c]) for c in columns]
        y = [float(rows[b][c]) for c in columns]
        print(f"{a + ' / ' + b:<36}{len(x):>3}{spearman(x, y):>8.2f}")


if __name__ == "__main__":
    main()
