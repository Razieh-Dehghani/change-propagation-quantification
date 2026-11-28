package tools.vitruv.framework.vsum.metrics.storage;

import tools.vitruv.framework.vsum.branch.data.ModelMergeResult;
import tools.vitruv.framework.vsum.metrics.calculation.MergeAttemptMetricsCalculation;
import tools.vitruv.framework.vsum.metrics.data.MergeAttemptMetricsResult;

/**
 * Owns a single long-lived {@link MergeAttemptMetricsCalculation} and accumulates the
 * {@link MergeAttemptMetricsResult} it produces for each merge attempt.
 *
 * <p>
 * Driven by {@link tools.vitruv.framework.vsum.metrics.MetricsPropagationListener} through
 * {@link #computeMetrics(ModelMergeResult)}. Accumulated results are retrieved and cleared via
 * {@link #drain()}.
 */
public class MergeAttemptMetricsBuffer extends AbstractMetricsBuffer<ModelMergeResult, MergeAttemptMetricsResult> {

    private final MergeAttemptMetricsCalculation mergeAttemptMetrics;

    public MergeAttemptMetricsBuffer() {
        this.mergeAttemptMetrics = new MergeAttemptMetricsCalculation();
    }

    @Override
    protected MergeAttemptMetricsResult compute(ModelMergeResult mergeResult) {
        return mergeAttemptMetrics.computeMetrics(mergeResult);
    }

    @Override
    protected String resultDescription() {
        return "merge attempt metrics result(s)";
    }
}
