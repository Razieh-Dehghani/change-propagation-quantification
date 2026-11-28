package tools.vitruv.framework.vsum.metrics.calculation;

/**
 * Outcome of evaluating a set of consistency constraints against a model state.
 *
 * @param totalEvaluated number of constraints that were successfully evaluated, i.e. satisfied
 *                        or violated; constraints that could not be evaluated (e.g. due to
 *                        compile errors) are excluded.
 * @param violated        number of evaluated constraints that were not satisfied.
 */
public record ConstraintCheckSummary(int totalEvaluated, int violated) {
}
