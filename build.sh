#!/usr/bin/env bash
# Builds the bundled Vitruvius projects in dependency order, then runs the functional tests of
# the metrics and the case study. Requires JDK 21 and internet access; see README.md.
set -euo pipefail
cd "$(dirname "$0")"

# -nsu: do not replace the locally built snapshots by newer ones from the public repository.
MVN_FLAGS=(-B -nsu)

run() { # run <directory> <maven arguments...>
  local dir=$1; shift
  echo
  echo "=== $dir: mvnw $* ==="
  (cd "$dir" && chmod +x mvnw && ./mvnw "${MVN_FLAGS[@]}" "$@")
}

run Vitruv-Change install -DskipTests
run Vitruv install -DskipTests
run Vitruv-DSLs install -DskipTests -pl '!vitruvocl/vitruvocl-vscode-extension'

run Vitruv -pl vsum test \
  -Dtest='BasicMetricsTest,MergeAttemptsMetricsTest,MergeConflictMetricsTest,PropagationBehaviourMetricsTest,ConsistencyOutcomeMetricsTests'

run Vitruv-Metrics-Testing/casestudy -pl vsum -am test \
  -Dtest='BrakeCaseStudyIntegrationTest,RequirementsChainScenarioTest' -Dsurefire.failIfNoSpecifiedTests=false

echo
echo "All functional tests and case study scenarios passed."
