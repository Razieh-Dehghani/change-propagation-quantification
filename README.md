# Replication Package: Measuring What Propagates

This repository is the replication package of the paper

> **Measuring What Propagates: A Metric Suite for Change Propagation and Branch Merging in
> View-Based Modeling**
> Raziyeh Dehghani, Martin Armbruster, Ella Hedwig Schroff, Thomas Alexander Voelk,
> Anne Koziolek, Tobias Düser — Karlsruhe Institute of Technology (KIT)

The paper proposes 18 metrics that quantify what happens when a consistency-preserving
framework propagates a change between models, and what happens when branches that propagated
independently are merged. The metrics are implemented as an extension of the
[Vitruvius](https://github.com/vitruv-tools/Vitruv) framework.

The package lets you

1. inspect the implementation of the metrics,
2. rerun the functional tests of the metrics,
3. rerun the eight case study scenarios (S1–S8) on the brake system example and compare the
   computed metric values with those reported in the paper,
4. rerun the overhead measurement on growing models,
5. recompute the redundancy analysis from the reported metric values, and
6. inspect the questionnaire and the anonymised responses of the user study, and
7. rerun the study in which language models estimate the metric values.

## Contents

| Path | Content |
| --- | --- |
| `Vitruv/` | Vitruvius core framework (including its branching and versioning layer), extended by the metrics package |
| `Vitruv-Change/` | Change metamodel and change propagation of Vitruvius, in the version the extension was built against |
| `Vitruv-DSLs/` | Reactions language used to specify the consistency preservation rules, and the VitruvOCL adapter for consistency constraints |
| `Vitruv-Metrics-Testing/casestudy/` | Case study on brake system, CAD, and requirements models: metamodels, consistency preservation rules, scenario tests, and the overhead measurement |
| `results/` | Metric values, change type counts, and overhead measurements (per scenario and for growing models) reported in the paper |
| `analysis/redundancy.py` | Script that recomputes the Spearman correlations of the redundancy analysis |
| `user-study/` | Questionnaire and anonymised responses of the user study |
| `llm-study/` | Prompts, protocol, scripts, and replies of the study in which language models estimate the metric values |
| `build.sh` | Builds everything and runs the functional tests and the case study |

### Where to find the metrics

The metrics extension lives in
`Vitruv/vsum/src/main/java/tools/vitruv/framework/vsum/metrics/`:

| Package | Role |
| --- | --- |
| `MetricsPropagationListener` | Single entry point. Listens to propagation runs (`ChangePropagationListener`) and merge attempts (`MergeListener`) and forwards them to the buffers |
| `storage/` | One buffer per metric category; collects the computed results and hands them out via `drain()` |
| `calculation/` | The metric computations, and the `ConsistencyConstraintChecker` interface through which consistency results are obtained |
| `data/` | Immutable result records, one per category |

The metric categories of the paper map to the code as follows.

| Category in the paper | Metrics | Classes (`*Buffer`, `*Calculation`, `*Result`) |
| --- | --- | --- |
| Basic | FCS, ECS, ECOC, MCS, CTC, CPT | `BasicMetrics*` |
| Propagation behaviour | OCC, ECC, IS, PD | `PropagationBehaviourMetrics*` |
| Consistency outcome | CVC, CPS | `ConsistencyOutcomeMetrics*` |
| Merge conflict | CD, MOSR, SCC | `MergeConflictMetrics*` |
| Merge attempt | BMSR, MF, MFSC | `MergeAttemptMetrics*` |

Further parts of the integration described in the paper:

- `MergeListener` and its notification in `MergeManager`
  (`Vitruv/vsum/src/main/java/tools/vitruv/framework/vsum/branch/`) report every merge attempt.
- `VsumConstraintChecker`
  (`Vitruv-DSLs/vitruvocl/language/src/main/java/tools/vitruv/dsls/vitruvocl/pipeline/`)
  implements `ConsistencyConstraintChecker` on top of VitruvOCL.

## Requirements

- Linux or macOS (Windows via WSL)
- JDK 21 (a full JDK, not only a JRE)
- Git
- Internet access during the build (Maven downloads its dependencies)
- Python 3.8 or later, only for `analysis/redundancy.py`

Maven does not need to be installed; every project ships a Maven wrapper (`mvnw`).

## Quick start

```bash
git clone https://github.com/Razieh-Dehghani/change-propagation-quantification.git
cd change-propagation-quantification
./build.sh
```

`build.sh` installs the three framework projects into the local Maven repository (`~/.m2`),
runs the functional tests of the metrics, and runs the case study. The first run downloads all
dependencies and takes roughly 10 to 15 minutes; it ends with the message
`All functional tests and case study scenarios passed.`

## Step by step

The projects depend on each other and must be built in this order. The option `-nsu` keeps
Maven from replacing the locally built snapshot artifacts by newer ones from the public
snapshot repository, which would not contain the metrics extension.

### 1. Build the framework

```bash
(cd Vitruv-Change && ./mvnw -nsu install -DskipTests)
(cd Vitruv        && ./mvnw -nsu install -DskipTests)
(cd Vitruv-DSLs   && ./mvnw -nsu install -DskipTests -pl '!vitruvocl/vitruvocl-vscode-extension')
```

### 2. Run the functional tests (EQ1)

```bash
cd Vitruv
./mvnw -nsu -pl vsum test \
  -Dtest='BasicMetricsTest,MergeAttemptsMetricsTest,MergeConflictMetricsTest,PropagationBehaviourMetricsTest,ConsistencyOutcomeMetricsTests'
```

The five test classes, one per metric category, are located in
`Vitruv/vsum/src/test/java/tools/vitruv/framework/vsum/metrics/`. Maven reports
115 executed tests, all of which pass.

### 3. Run the case study (EQ1–EQ4)

```bash
cd Vitruv-Metrics-Testing/casestudy
./mvnw -nsu -pl vsum -am test \
  -Dtest='BrakeCaseStudyIntegrationTest,RequirementsChainScenarioTest' -Dsurefire.failIfNoSpecifiedTests=false
```

`BrakeCaseStudyIntegrationTest` (in `vsum/src/test/java/tools/vitruv/methodologisttemplate/vsum/`)
contains one test for each of the scenarios S1–S7, and `RequirementsChainScenarioTest` contains
S8 (8 tests in total). Each test performs the scenario on a fresh V-SUM, asserts the
expected metric values, and prints the collected metric results and the measured overhead
to the console.

| Scenario | Description |
| --- | --- |
| S1 | Change one disk diameter |
| S2 | Change four attributes of two components (numeric, Boolean, and string parameters) |
| S3 | Add a second brake disk (S3a) and delete it again (S3d) |
| S4 | Edit a CAD parameter outside the framework (external drift) |
| S5 | Merge two branches that change independent attributes |
| S6 | Merge two branches that change the same disk diameter to different values |
| S7 | Merge two branches with structural changes, non-conflicting edits of the same element, and one genuine conflict |
| S8 | Raise the minimum disk diameter in a requirements model; the change propagates in two steps, from the requirement to two brake disks and from each disk to the CAD model |

The parts of the case study:

- Metamodels: `model/src/main/ecore/brakesystem.ecore`, `cad.ecore`, and `requirements.ecore`
  (the requirements model is part of the V-SUM in S8 only)
- Consistency preservation rules:
  `consistency/src/main/reactions/tools/vitruv/branching/test/consistency/brakesystem2cad.reactions`
  and `cad2brakesystem.reactions`; for S8 additionally `brakesystem2requirements.reactions` and
  `requirements2brakesystem.reactions`
- Initial model state, the consistency constraints, and helper operations:
  `AbstractBrakeCaseStudyTest`
- Overhead measurement:
  `vsum/src/main/java/tools/vitruv/methodologisttemplate/vsum/metrics/PropagationOverheadCalculation.java`

### 4. Run the overhead measurement on growing models (EQ4)

```bash
cd Vitruv-Metrics-Testing/casestudy
./mvnw -nsu -pl vsum -am test -Dtest=OverheadScalingTest -Dsurefire.failIfNoSpecifiedTests=false | grep SCALING
```

`OverheadScalingTest` extends the brake system to 1, 10, 100, and 1,000 brake disks and
measures the overhead of metric collection for a change of one disk diameter (`single`) and
for a change of all disk diameters in one commit (`bulk`). Each configuration is measured ten
times after ten warm-up runs. The test prints one CSV line per configuration with the mean
propagation time, the mean overhead, and the mean relative overhead with and without the
consistency outcome metrics. This measurement is not part of `build.sh`.

## Reported data

| File | Corresponds to |
| --- | --- |
| `results/metric-values.csv` | Metric values per scenario (Table 2 of the paper). Empty cells mean that the metric does not apply to the scenario |
| `results/change-type-counts.csv` | Change Type Count (CTC) per scenario |
| `results/overhead.csv` | Mean relative overhead of metric collection per scenario over ten runs (Table 4) |
| `results/overhead-scaling.csv` | Overhead for growing models (Table 5): means over three executions of `OverheadScalingTest` |

Merge Frequency (MF) is not listed because it depends on the time of day at which the scenario
runs. The overhead depends on the machine; expect the absolute numbers of a rerun to differ
from the reported ones. `overhead.csv` and `overhead-scaling.csv` were measured on different
machines.

### Redundancy analysis (EQ3)

```bash
python3 analysis/redundancy.py
```

The script reads `results/metric-values.csv` and prints the Spearman rank correlation of every
candidate pair of the redundancy analysis. It needs no additional packages.

## User study (EQ5)

| File | Content |
| --- | --- |
| `user-study/questionnaire.md` | The questionnaire with its three rounds |
| `user-study/responses-round1.csv` | Background of the participants and their estimates before knowing the metrics |
| `user-study/responses-round2.csv` | Estimated metric values per participant, together with the actual values |
| `user-study/responses-round3.csv` | Ratings of usefulness and interpretability (1–5) |

Participants are identified as R1–R4. Empty cells are questions a participant did not answer.
Free-text answers are not included.

## LLM estimation study

In `llm-study/`, three locally hosted language models receive the task of round 2 of the user
study: estimating the metric values of scenario S7, and additionally of S8, from the models
and the consistency preservation rules alone.

| File | Content |
| --- | --- |
| `llm-study/PROTOCOL.md` | Design and procedure of the study |
| `llm-study/MODELS.md` | The three models and how to access them |
| `llm-study/prompts/` | The four prompts (S7 and S8, zero-shot and few-shot) |
| `llm-study/build_prompts.py` | Generates the prompts from the rule files of the case study |
| `llm-study/run_study.py` | Sends the prompts to an OpenAI-compatible API and stores the replies |
| `llm-study/responses/<model>/` | The replies, with the complete API responses. The service returned the same cached reply for all ten runs of a prompt, so there is one independent reply per model and prompt (see `PROTOCOL.md`) |
| `llm-study/results.csv`, `summary.csv`, `summary.tex` | Scores per metric and the aggregated summary underlying Table 6 of the paper |
| `llm-study/ground-truth.json` | Measured metric values of S7 and S8 |
| `llm-study/score.py` | Compares the replies with the measured values and writes `results.csv` |
| `llm-study/make_paper_table.py` | Aggregates `results.csv` into the table of the paper (`summary.csv`, `summary.tex`) |

## Notes

- The editor tooling of VitruvOCL (VS Code extension and its prebuilt binaries) is not needed
  to replicate the results and is excluded from the build; the prebuilt binaries were removed
  from this package to keep it small.
- The framework code is a snapshot of the Vitruvius repositories
  ([Vitruv](https://github.com/vitruv-tools/Vitruv),
  [Vitruv-Change](https://github.com/vitruv-tools/Vitruv-Change),
  [Vitruv-DSLs](https://github.com/vitruv-tools/Vitruv-DSLs)) with the extension applied.
  The branching support the merge metrics rely on is developed in the
  [`feature/branch-change-propagation`](https://github.com/vitruv-tools/Vitruv/tree/feature/branch-change-propagation)
  branch of Vitruv.

## License

The content of this repository is provided under the Eclipse Public License 2.0 (see
`LICENSE`), unless a subdirectory contains its own license file. The Vitruvius projects in
`Vitruv/`, `Vitruv-Change/`, and `Vitruv-DSLs/` keep their original licenses.

## Contact

Raziyeh Dehghani, KASTEL – Institute of Information Security and Dependability,
Karlsruhe Institute of Technology (KIT)
