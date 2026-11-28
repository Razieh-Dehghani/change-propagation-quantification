package tools.vitruv.framework.vsum.metrics.data;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Merge-quality metrics computed by
 * {@link tools.vitruv.framework.vsum.metrics.calculation.MergeConflictMetricsCalculation} from
 * the {@link tools.vitruv.framework.vsum.branch.data.ReplayResult} of a single merge attempt, and
 * accumulated by {@link tools.vitruv.framework.vsum.metrics.storage.MergeConflictMetricsBuffer}.
 *
 * @param calcStart                  when the calculation of the metrics started
 * @param calcStop                   when the calculation of the metrics finished
 * @param conflictDensity            share of changed (element, feature) pairs across both
 *                                    branches that are involved in a semantic conflict, or
 *                                    {@code -1} when no branch analysis was performed.
 * @param mergeOperationSuccessRate  share of changed (element, feature) pairs across both
 *                                    branches that merge without conflict (changed on only one
 *                                    branch, or changed on both without conflicting), or
 *                                    {@code -1} when no branch analysis was performed.
 * @param semanticConflictCount      number of semantic conflicts detected, or {@code -1} when no
 *                                    branch analysis was performed.
 */
public record MergeConflictMetricsResult (
  LocalDateTime calcStart,
  LocalDateTime calcStop,
  float conflictDensity,
  float mergeOperationSuccessRate,
  int semanticConflictCount
  ) implements MetricsResult {


  @Override
  public String toString() {
    Duration d = Duration.between(calcStart, calcStop);
    return "MergeConflictMetricsResult(calculated in " 
        + d.toMinutes() + "m " + d.toSeconds() % 60 + "s " + d.toMillis() % 1000 + "ms " + d.toNanos() / 1000 % 1000 + "μs)"
        + "{"
        + "conflictDensity=" + conflictDensity
        + ", mergeOperationSuccessRate=" + mergeOperationSuccessRate
        + ", semanticConflictCount=" + semanticConflictCount
        + "}\n";
  }
}
