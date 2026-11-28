#!/usr/bin/env python3
"""Generates the prompts of the LLM estimation study into prompts/.

The prompts embed the consistency preservation rules of the case study verbatim, so they are
regenerated from the rule files instead of being maintained by hand.

Usage: python3 llm-study/build_prompts.py
"""
from pathlib import Path

HERE = Path(__file__).resolve().parent
RULES = HERE.parent / "Vitruv-Metrics-Testing/casestudy/consistency/src/main/reactions/tools/vitruv/branching/test/consistency"


def rules(*names):
    return "\n\n".join(f"File `{n}.reactions`:\n\n```\n{(RULES / (n + '.reactions')).read_text().strip()}\n```" for n in names)


INTRO = """You are given a small model-driven engineering setup built with the Vitruvius framework. Several
models are kept consistent by consistency preservation rules (CPRs): when a user edits one model,
the CPRs react and apply follow-up changes to the other models. Your task is to estimate, by
reasoning about the models and the rules, the values of a set of metrics that describe one such
change propagation. Do not write or execute code; reason from the material below.
"""

METAMODELS = """## Models

**BrakeSystem model** (file `brakesystem.model`)

- `Brakesystem`: root element; contains any number of `brakeComponents`
- `BrakeDisk` (a brake component): `id : String`, `diameterInMM : float`, `brakeDiskThicknessInMM : float`, `ventilated : boolean`
- `ABSSensor` (a brake component): `id : String`, `lengthInMM : float`, `numberOfPins : int`
- `BrakeCaliper` (a brake component): `id : String`, `pistonDiameterInMM : float`, `type : String`

**CAD model** (file `example.cad`)

- `CAD_Model`: root element; contains any number of `namespaces`
- `Namespace`: `id : String`; contains any number of `parameters`
- `NumericParameter`: `name : String`, `value : float`
- `StringParameter`: `name : String`, `value : String`
- `BooleanParameter`: `name : String`, `value : boolean`
"""

REQUIREMENTS_METAMODEL = """
**Requirements model** (file `example.requirements`)

- `RequirementsSpecification`: root element; contains any number of `requirements`
- `MinDiskDiameterRequirement`: `id : String`, `description : String`, `minDiameterInMM : float`
"""

CONVENTIONS = """## How changes are recorded and propagated

Every edit is recorded as a sequence of *atomic changes*:

- creating an element is one atomic change;
- inserting an element into a containment reference (e.g., a disk into `brakeComponents`) is one
  atomic change, which affects the containing element;
- assigning an attribute value is one atomic change, but only if the value actually changes.
  Assigning the default value of the type to a new element (`false`, `0`, no string) is not a change;
- deleting an element consists of one atomic change that removes it from its containment
  reference and one atomic change that deletes the element; every element contained in the
  deleted element is deleted by one further atomic change each.

The atomic changes performed by the user are the *original changes*. The framework hands them to
the CPRs. The atomic changes that the CPRs perform are the *consequential changes*. Consequential
changes are again handed to the CPRs and may trigger further CPRs, until no CPR produces a change
anymore. A CPR may execute without changing anything.
"""

METRICS = """## Metrics

For one propagation run (one commit of user edits including everything the CPRs do in response):

- **FCS** (File Change Size): number of distinct model files that contain a changed element.
- **ECS** (Element Change Size): number of distinct model elements affected by at least one
  atomic change (original or consequential).
- **ECOC** (Element Change Operation Count): total number of atomic changes, original plus
  consequential.
- **original**: number of original atomic changes.
- **consequential**: number of consequential atomic changes.
- **PD** (Propagation Depth): length of the longest chain of rule-triggered propagation steps. A
  run in which the user edit triggers CPRs whose changes trigger no further change has depth 1.
"""

MERGE_METRICS = """
For one merge of a branch into the main branch:

- **SCC** (Semantic Conflict Count): number of semantic conflicts. Two branches are in conflict
  on an (element, feature) pair if both changed this feature of this element to different values.
- **CD** (Conflict Density): number of conflicts divided by the number of distinct
  (element, feature) pairs modified on either of the two branches. A value between 0 and 1.
"""

INITIAL = """## Initial state

The BrakeSystem model contains

- `sensor1 : ABSSensor` with `lengthInMM = 42.5`, `numberOfPins = 4`
- `caliper1 : BrakeCaliper` with `pistonDiameterInMM = 54.0`, `type = "floating"`
- `disk1 : BrakeDisk` with `diameterInMM = 320.0`, `brakeDiskThicknessInMM = 28.0`, `ventilated = true`

The CAD model is consistent with it: it contains one namespace per brake component with the
parameters that the rules below create.
"""

EXAMPLES = """## Worked examples

The following runs start from the initial state above (each one independently). Their metric
values were measured by the framework.

Example 1. The user changes `disk1.diameterInMM` from 320 to 350.
`{"FCS": 2, "ECS": 2, "ECOC": 2, "original": 1, "consequential": 1, "PD": 1}`

Example 2. The user changes, in one commit, `disk1.diameterInMM` to 350, `disk1.brakeDiskThicknessInMM`
to 32, `disk1.ventilated` to false, and `caliper1.type` to "fixed".
`{"FCS": 2, "ECS": 6, "ECOC": 8, "original": 4, "consequential": 4, "PD": 1}`

Example 3. The user adds a new brake disk `disk2` with `diameterInMM = 310`,
`brakeDiskThicknessInMM = 26`, `ventilated = true`.
`{"FCS": 2, "ECS": 7, "ECOC": 21, "original": 6, "consequential": 15, "PD": 1}`
"""

S7_TASK = """## Task

Two engineers start from the initial state on two branches.

**Branch A**, one commit:

- add a new brake disk `disk2` with `diameterInMM = 310.0`, `brakeDiskThicknessInMM = 26.0`, `ventilated = false`
- change `caliper1.pistonDiameterInMM` from 54.0 to 58.0
- change `disk1.diameterInMM` from 320.0 to 345.0

**Branch B**, one commit:

- delete `sensor1`
- change `caliper1.type` from "floating" to "fixed"
- change `disk1.diameterInMM` from 320.0 to 300.0
- change `disk1.ventilated` from true to false

Branch A is merged into the main branch first. Then branch B is merged into the main branch.

Estimate the six run metrics for the propagation run of branch A and for the propagation run of
branch B, and the two merge metrics for the merge of branch B.

You may explain your reasoning. End your answer with exactly one JSON object of this form and
nothing after it:

```json
{"branch_a": {"FCS": 0, "ECS": 0, "ECOC": 0, "original": 0, "consequential": 0, "PD": 0},
 "branch_b": {"FCS": 0, "ECS": 0, "ECOC": 0, "original": 0, "consequential": 0, "PD": 0},
 "merge_b": {"SCC": 0, "CD": 0.0}}
```
"""

S8_STATE = """
For this task, the setup contains a third model, the Requirements model, and the initial state
is extended as follows:

- the BrakeSystem model additionally contains `disk2 : BrakeDisk` with `diameterInMM = 310.0`,
  `brakeDiskThicknessInMM = 26.0`, `ventilated = false` (with its namespace in the CAD model);
- the Requirements model contains `R1 : MinDiskDiameterRequirement` with `minDiameterInMM = 300.0`.
"""

S8_TASK = """## Task

The user changes `R1.minDiameterInMM` from 300.0 to 330.0 in one commit.

Estimate the six run metrics for this propagation run.

You may explain your reasoning. End your answer with exactly one JSON object of this form and
nothing after it:

```json
{"run": {"FCS": 0, "ECS": 0, "ECOC": 0, "original": 0, "consequential": 0, "PD": 0}}
```
"""


def build(scenario, few_shot):
    parts = [INTRO, METAMODELS]
    if scenario == "s8":
        parts[-1] = METAMODELS + REQUIREMENTS_METAMODEL
    parts.append(CONVENTIONS)
    rule_files = ["brakesystem2cad", "cad2brakesystem"]
    if scenario == "s8":
        rule_files += ["brakesystem2requirements", "requirements2brakesystem"]
    parts.append("## Consistency preservation rules\n\n" + rules(*rule_files) + "\n")
    parts.append(METRICS + (MERGE_METRICS if scenario == "s7" else ""))
    parts.append(INITIAL)
    if few_shot:
        parts.append(EXAMPLES)
    if scenario == "s8":
        parts.append(S8_STATE)
    parts.append(S7_TASK if scenario == "s7" else S8_TASK)
    return "\n".join(p.strip("\n") + "\n" for p in parts)


def main():
    out = HERE / "prompts"
    out.mkdir(exist_ok=True)
    for scenario in ("s7", "s8"):
        for few_shot in (False, True):
            name = f"{scenario}-{'few-shot' if few_shot else 'zero-shot'}.md"
            (out / name).write_text(build(scenario, few_shot))
            print("wrote", out / name)


if __name__ == "__main__":
    main()
