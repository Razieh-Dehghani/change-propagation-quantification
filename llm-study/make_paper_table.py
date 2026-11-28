#!/usr/bin/env python3
"""Summarises the study for the paper: one row per model and condition, plus the participants.

Reads results.csv (written by score.py), the replies under responses/, and the estimates of the
participants of the user study, and writes summary.csv and summary.tex (the table of the paper).
Two measures are reported per scenario, over all requested metric values:

- exact: share of estimates that equal the measured value;
- MARE: mean absolute relative error of the estimates.

Usage: python3 llm-study/make_paper_table.py
"""
import csv
import json
import statistics
from collections import defaultdict
from pathlib import Path

from score import NAME, TRUTH, last_json_object

HERE = Path(__file__).resolve().parent
NAMES = {  # directory under responses/ -> name in the paper
    "kit.mistral-small-4-119b-a8b": "Mistral Small 4",
    "kit.deepseek-v4-flash": "DeepSeek V4 Flash",
    "kit.glm-5.3-flash": "GLM-5.3 Flash",
}


def measures(pairs):
    """pairs: list of (estimate, actual). Returns (exact share in %, MARE in %)."""
    if not pairs:
        return None, None
    exact = 100 * sum(1 for e, a in pairs if abs(e - a) < 1e-9) / len(pairs)
    mare = 100 * statistics.mean(abs(e - a) / a for e, a in pairs)
    return exact, mare


def participants():
    """Estimates of the user study (S7 only), for the metrics that the models are asked for."""
    pairs = []
    with (HERE.parent / "user-study" / "responses-round2.csv").open(newline="") as f:
        for row in csv.DictReader(f):
            if not row["actual"]:
                continue
            for participant in ("R1", "R2", "R3", "R4"):
                if row[participant]:
                    pairs.append((float(row[participant]), float(row["actual"])))
    return pairs


def model_pairs():
    pairs = defaultdict(list)  # (model, condition, scenario) -> [(estimate, actual)]
    for path in sorted((HERE / "responses").glob("*/*.txt")):
        match = NAME.match(path.name)
        if not match:
            continue
        scenario, condition = match.group(1), match.group(2)
        answer = last_json_object(path.read_text()) or {}
        for group, metrics in TRUTH[scenario].items():
            for metric, actual in metrics.items():
                value = answer.get(group, {}).get(metric) if isinstance(answer.get(group), dict) else None
                if isinstance(value, (int, float)) and not isinstance(value, bool):
                    pairs[(path.parent.name, condition, scenario)].append((float(value), actual))
    return pairs


def cell(value):
    return "--" if value is None else f"{value:.0f}"


def main():
    pairs = model_pairs()
    if not pairs:
        raise SystemExit("No replies found under responses/. Run run_study.py first.")
    rows = [("Participants ($n = 4$)", "--") + measures(participants()) + (None, None)]
    models = sorted({model for model, _, _ in pairs}, key=lambda m: list(NAMES).index(m) if m in NAMES else 99)
    for model in models:
        for condition in ("zero-shot", "few-shot"):
            rows.append((NAMES.get(model, model), condition)
                        + measures(pairs.get((model, condition, "s7"), []))
                        + measures(pairs.get((model, condition, "s8"), [])))

    with (HERE / "summary.csv").open("w", newline="") as f:
        writer = csv.writer(f, lineterminator="\n")
        writer.writerow(["estimator", "condition", "s7_exact_percent", "s7_mare_percent", "s8_exact_percent", "s8_mare_percent"])
        for row in rows:
            writer.writerow([row[0].replace("$", ""), row[1]] + ["" if v is None else f"{v:.1f}" for v in row[2:]])

    lines = [r"\begin{tabular}{@{}l l rr rr@{}}", r"\toprule",
             r" & & \multicolumn{2}{c}{\textbf{S7}} & \multicolumn{2}{c}{\textbf{S8}} \\",
             r"\cmidrule(lr){3-4}\cmidrule(l){5-6}",
             r"\textbf{Estimator} & \textbf{Prompt} & exact & MARE & exact & MARE \\", r"\midrule"]
    previous = None
    for row in rows:
        name = "" if row[0] == previous else row[0]
        previous = row[0]
        lines.append(f"{name} & {row[1]} & {cell(row[2])} & {cell(row[3])} & {cell(row[4])} & {cell(row[5])} \\\\")
    lines += [r"\bottomrule", r"\end{tabular}"]
    (HERE / "summary.tex").write_text("\n".join(lines) + "\n")
    print((HERE / "summary.csv").read_text())
    print("Wrote", HERE / "summary.csv", "and", HERE / "summary.tex")


if __name__ == "__main__":
    main()
