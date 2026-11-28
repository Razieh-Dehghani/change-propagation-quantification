package tools.vitruv.framework.vsum.metrics.storage;

import tools.vitruv.change.composite.description.PropagatedChange;
import tools.vitruv.framework.vsum.metrics.calculation.ConsistencyConstraintChecker;
import tools.vitruv.framework.vsum.metrics.calculation.ConsistencyOutcomeMetricsCalculation;
import tools.vitruv.framework.vsum.metrics.data.ConsistencyOutcomeMetricsResult;

/**
 * Owns a single long-lived {@link ConsistencyOutcomeMetricsCalculation} and accumulates the
 * {@link ConsistencyOutcomeMetricsResult} it produces for each change propagation.
 *
 * <p>
 * Driven by {@link tools.vitruv.framework.vsum.metrics.MetricsPropagationListener} through
 * {@link #computeMetrics(Iterable)}.
 * Accumulated results are retrieved and cleared via {@link #drain()}.
 */
public class ConsistencyOutcomeMetricsBuffer extends AbstractMetricsBuffer<Iterable<PropagatedChange>, ConsistencyOutcomeMetricsResult> {

    private final ConsistencyOutcomeMetricsCalculation consOutcomeMetrics;

    /**
     * @param constraintChecker evaluates the consistency constraints registered for the VSUM
     *                          being monitored.
     **/
    public ConsistencyOutcomeMetricsBuffer(ConsistencyConstraintChecker constraintChecker) {
        consOutcomeMetrics = new ConsistencyOutcomeMetricsCalculation(constraintChecker);
    }


    @Override
    protected ConsistencyOutcomeMetricsResult compute(Iterable<PropagatedChange> propagatedChanges) {
        return consOutcomeMetrics.computeMetrics(propagatedChanges);
    }

    @Override
    protected String resultDescription() {
        return "consistency outcome metrics result(s)";
    }
}
