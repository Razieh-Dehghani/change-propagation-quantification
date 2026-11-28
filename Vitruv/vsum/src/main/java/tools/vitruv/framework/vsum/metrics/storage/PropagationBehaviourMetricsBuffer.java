package tools.vitruv.framework.vsum.metrics.storage;

import tools.vitruv.change.composite.description.PropagatedChange;
import tools.vitruv.framework.vsum.metrics.calculation.PropagationBehaviourMetricsCalculation;
import tools.vitruv.framework.vsum.metrics.data.PropagationBehaviourMetricsResult;

/**
 * Accumulates the {@link PropagationBehaviourMetricsResult} produced by a
 * {@link PropagationBehaviourMetricsCalculation} for each change propagation.
 *
 * <p>
 * The {@link PropagationBehaviourMetricsCalculation} passed in must be the same instance that is
 * registered as a {@link tools.vitruv.change.propagation.ChangePropagationObserver} on the
 * virtual model; otherwise its CPRCounter is never incremented and executedCPRCount stays 0.
 *
 * <p>
 * Driven by {@link tools.vitruv.framework.vsum.metrics.MetricsPropagationListener} through
 * {@link #computeMetrics(Iterable)}.
 * Accumulated results are retrieved and cleared via {@link #drain()}.
 */
public class PropagationBehaviourMetricsBuffer
        extends AbstractMetricsBuffer<Iterable<PropagatedChange>, PropagationBehaviourMetricsResult> {

    private final PropagationBehaviourMetricsCalculation propBehaviourMetrics;

    public PropagationBehaviourMetricsBuffer(PropagationBehaviourMetricsCalculation propBehaviourCalculator) {
        this.propBehaviourMetrics = propBehaviourCalculator;
    }

    @Override
    protected PropagationBehaviourMetricsResult compute(Iterable<PropagatedChange> propagatedChanges) {
        return propBehaviourMetrics.computeMetrics(propagatedChanges);
    }

    @Override
    protected String resultDescription() {
        return "propagation behaviour metrics result(s)";
    }
}
