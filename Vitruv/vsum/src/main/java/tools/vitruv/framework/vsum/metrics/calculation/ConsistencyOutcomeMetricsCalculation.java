package tools.vitruv.framework.vsum.metrics.calculation;

import java.time.LocalDateTime;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import tools.vitruv.change.composite.description.PropagatedChange;
import tools.vitruv.framework.vsum.metrics.data.ConsistencyOutcomeMetricsResult;

/**
 * Computes consistency outcome metrics (consistency violation count,
 * consistency preservation scope) and returns them as a {@link ConsistencyOutcomeMetricsResult}.
 *
 * <p>
 * Driven by {@link tools.vitruv.framework.vsum.metrics.storage.ConsistencyOutcomeMetricsBuffer}.
 */
public class ConsistencyOutcomeMetricsCalculation {

  private final ConsistencyConstraintChecker constraintChecker;

  private static final Logger LOGGER = LogManager.getLogger(ConsistencyOutcomeMetricsCalculation.class);


  public ConsistencyOutcomeMetricsCalculation(ConsistencyConstraintChecker constraintChecker) {
    this.constraintChecker = constraintChecker;
  }


  public ConsistencyOutcomeMetricsResult computeMetrics(Iterable<PropagatedChange> propagatedChanges) {
    LocalDateTime calcStart = LocalDateTime.now();

    LOGGER.debug("Computing consistency outcome metrics");

    ConstraintCheckSummary summary = constraintChecker.checkConstraints();
    // ---- Consistency Violation Count ----
    int consistencyViolationCount = summary.violated();
    
    float consistencyPreservationScope = computeConsistencyPreservationScope(summary);

    LocalDateTime calcStop = LocalDateTime.now();

    LOGGER.debug("consistencyViolationCount={}, consistencyPreservationScope={}",
        consistencyViolationCount, consistencyPreservationScope);

    return new ConsistencyOutcomeMetricsResult(
        calcStart, calcStop, consistencyViolationCount, consistencyPreservationScope);
  }

  // ---- Consistency Preservation Scope ----
  private float computeConsistencyPreservationScope(ConstraintCheckSummary summary) {
    if (summary.totalEvaluated() == 0) {
      return 1f;
    }
    return (float) (summary.totalEvaluated() - summary.violated()) / summary.totalEvaluated();
  }

}
