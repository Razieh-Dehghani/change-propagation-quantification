#!/usr/bin/env python3
"""Scores the responses of the LLM estimation study against the measured metric values.

Expects one file per run:

    responses/<model>/<scenario>-<condition>-<run>.txt
    e.g. responses/model-x/s7-zero-shot-01.txt

Each file holds the complete, unedited reply of the model. The last JSON object in the reply
is taken as the answer. The script prints a summary per model, scenario, and condition, and
writes all rows to results.csv. It uses only the Python standard library.

Usage: python3 llm-study/score.py
"""
import csv
import json
import re
import statistics
from collections import defaultdict
from pathlib import Path

HERE = Path(__file__).resolve().parent
TRUTH = json.loads((HERE / "ground-truth.json").read_text())
NAME = re.compile(r"^(s7|s8)-(zero-shot|few-shot)-(\d+)\.txt$")


def last_json_object(text):
    """Returns the last top-level JSON object contained in text, or None."""
    decoder = json.JSONDecoder()
    found = None
    index = text.find("{")
    while index != -1:
        try:
            value, end = decoder.raw_decode(text, index)
            if isinstance(value, dict):
                found = value
            index = text.find("{", end)
        except json.JSONDecodeError:
            index = text.find("{", index + 1)
    return found


def main():
    estimates = defaultdict(list)  # (model, scenario, condition, group, metric) -> values
    invalid = defaultdict(int)     # (model, scenario, condition) -> unusable replies
    runs = defaultdict(int)
    for path in sorted((HERE / "responses").glob("*/*.txt")):
        match = NAME.match(path.name)
        if not match:
            print(f"skipped (unexpected file name): {path}")
            continue
        scenario, condition = match.group(1), match.group(2)
        key = (path.parent.name, scenario, condition)
        runs[key] += 1
        answer = last_json_object(path.read_text())
        if answer is None:
            invalid[key] += 1
            print(f"no JSON answer found: {path}")
            continue
        for group, metrics in TRUTH[scenario].items():
            for metric in metrics:
                value = answer.get(group, {}).get(metric) if isinstance(answer.get(group), dict) else None
                if isinstance(value, (int, float)) and not isinstance(value, bool):
                    estimates[key + (group, metric)].append(float(value))
                else:
                    print(f"missing value {group}.{metric}: {path}")

    rows = []
    for (model, scenario, condition, group, metric), values in sorted(estimates.items()):
        truth = TRUTH[scenario][group][metric]
        mean = statistics.mean(values)
        exact = sum(1 for v in values if abs(v - truth) < 1e-9)
        rows.append({
            "model": model, "scenario": scenario, "condition": condition,
            "group": group, "metric": metric, "actual": truth, "answers": len(values),
            "mean_estimate": round(mean, 3),
            "min": min(values), "max": max(values),
            "sd": round(statistics.stdev(values), 3) if len(values) > 1 else 0.0,
            "mean_relative_deviation_percent": round(100 * (mean - truth) / truth, 1),
            "mean_absolute_relative_error_percent":
                round(100 * statistics.mean(abs(v - truth) / truth for v in values), 1),
            "exact_matches": exact,
            "exact_match_rate_percent": round(100 * exact / len(values), 1),
        })

    if not rows:
        print("No responses found under", HERE / "responses")
        return
    with (HERE / "results.csv").open("w", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=list(rows[0]), lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)

    current = None
    for row in rows:
        key = (row["model"], row["scenario"], row["condition"])
        if key != current:
            current = key
            print(f"\n{key[0]} | {key[1]} | {key[2]} | runs: {runs[key]}, unusable replies: {invalid[key]}")
            print(f"  {'metric':<24}{'actual':>7}{'mean':>8}{'min':>6}{'max':>6}{'dev %':>8}{'exact':>9}")
        label = f"{row['group']}.{row['metric']}"
        print(f"  {label:<24}{row['actual']:>7}{row['mean_estimate']:>8}{row['min']:>6g}{row['max']:>6g}"
              f"{row['mean_relative_deviation_percent']:>8}{row['exact_matches']:>5}/{row['answers']}")
    print(f"\nWrote {HERE / 'results.csv'}")


if __name__ == "__main__":
    main()
