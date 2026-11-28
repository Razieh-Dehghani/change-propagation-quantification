package tools.vitruv.framework.vsum.metrics.calculation;

/**
 * Evaluates the consistency constraints registered for a specific VSUM against its current
 * model state.
 *
 * <p>
 * Implemented outside this module (e.g. by an OCL-based constraint evaluator) so that
 * {@link ConsistencyOutcomeMetricsCalculation} stays independent of any particular
 * constraint language or evaluation engine.
 */
public interface ConsistencyConstraintChecker {

  /**
   * Evaluates all registered consistency constraints against the current model state.
   *
   * @return summary of how many constraints were evaluated and how many of those were violated.
   */
  ConstraintCheckSummary checkConstraints();
}
