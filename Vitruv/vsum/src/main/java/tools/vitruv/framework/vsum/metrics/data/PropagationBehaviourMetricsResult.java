package tools.vitruv.framework.vsum.metrics.data;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Result of a single propagation behaviour metrics calculation, as produced by
 * {@link tools.vitruv.framework.vsum.metrics.calculation.PropagationBehaviourMetricsCalculation}.
 *
 * @param calcStart                 when the calculation of the metrics started
 * @param calcStop                  when the calculation of the metrics finished
 * @param originalChangeCount       number of {@link tools.vitruv.change.atomic.EChange}s belonging to the
 *                                  original change
 * @param consequentialChangeCount  number of {@link tools.vitruv.change.atomic.EChange}s produced as a
 *                                  consequence of the original change
 * @param executedCPRCount          number of Consistency Preservation Rules executed during propagation
 * @param impactScope               share of consequential changes among all changes
 * @param propagationDepth          length of the longest chain of consequential changes triggered by the
 *                                  original change
 */
public record PropagationBehaviourMetricsResult(
    LocalDateTime calcStart,
    LocalDateTime calcStop,
    int originalChangeCount,
    int consequentialChangeCount,
    int executedCPRCount,
    float impactScope,
    int propagationDepth
) implements MetricsResult {

  @Override
  public String toString() {
    Duration d = Duration.between(calcStart, calcStop); 
    return "PropagationBehaviourMetricsResult(calculated in " 
        + d.toMinutes() + "m " + d.toSeconds() % 60 + "s " + d.toMillis() % 1000 + "ms " + d.toNanos() / 1000 % 1000 + "μs)"
        + "{"
        + "originalConsequentialChangesCount=" + originalChangeCount + "/" + consequentialChangeCount
        + ", executedCPRCount=" + executedCPRCount
        + ", impactScope=" + impactScope
        + ", propagationDepth=" + propagationDepth
        + "}\n";
  }
}
