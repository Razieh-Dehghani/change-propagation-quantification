package tools.vitruv.framework.vsum.metrics.storage;

import tools.vitruv.change.composite.description.PropagatedChange;
import tools.vitruv.framework.views.ViewSource;
import tools.vitruv.framework.vsum.branch.storage.EChangeToEntryConverter;
import tools.vitruv.framework.vsum.branch.storage.SemanticChangeBuffer;
import tools.vitruv.framework.vsum.metrics.calculation.BasicMetricsCalculation;
import tools.vitruv.framework.vsum.metrics.data.BasicMetricsResult;

/**
 * Owns a single long-lived {@link BasicMetricsCalculation} and accumulates the
 * {@link BasicMetricsResult} it produces for each change propagation.
 *
 * <p>
 * Driven by {@link tools.vitruv.framework.vsum.metrics.MetricsPropagationListener} through the
 * two-phase {@link #onChangePropagationStart()} / {@link #computeMetrics(Iterable)} lifecycle:
 * the former captures a before-propagation snapshot on the underlying calculation, the latter
 * computes the result against that snapshot and stores it. Accumulated results are retrieved and
 * cleared via {@link #drain()}.
 */
public class BasicMetricsBuffer extends AbstractMetricsBuffer<Iterable<PropagatedChange>, BasicMetricsResult> {

    private final BasicMetricsCalculation basicMetrics;

    /**
     * @param viewSource          source of the models observed before/after propagation, used to
     *                            compute {@link BasicMetricsResult#modelSizeBefore()} and
     *                            {@link BasicMetricsResult#modelSizeAfter()}.
     * @param eChangeConverter    resolves raw {@code EChange}s to the semantic entries used for
     *                            element-size and change-type-count calculations.
     * @param semanticChangeBuffer resolves the resource URIs used for file-change-size calculation.
     */
    public BasicMetricsBuffer (ViewSource viewSource, EChangeToEntryConverter eChangeConverter, SemanticChangeBuffer semanticChangeBuffer) {
        basicMetrics = new BasicMetricsCalculation(viewSource, eChangeConverter, semanticChangeBuffer);
    }

    /**
     * Captures a before-propagation snapshot on the underlying {@link BasicMetricsCalculation}.
     * Must be called once before the matching {@link #computeMetrics(Iterable)} call.
     */
    public void onChangePropagationStart() {
        basicMetrics.onChangePropagationStart();
    }

    @Override
    protected BasicMetricsResult compute(Iterable<PropagatedChange> propagatedChanges) {
        return basicMetrics.computeMetrics(propagatedChanges);
    }

    @Override
    protected String resultDescription() {
        return "basic metrics result(s)";
    }
}
