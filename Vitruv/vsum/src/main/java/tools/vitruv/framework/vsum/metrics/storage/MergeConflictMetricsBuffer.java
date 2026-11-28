package tools.vitruv.framework.vsum.metrics.storage;

import tools.vitruv.framework.vsum.branch.data.ReplayResult;
import tools.vitruv.framework.vsum.metrics.calculation.MergeConflictMetricsCalculation;
import tools.vitruv.framework.vsum.metrics.data.MergeConflictMetricsResult;

/**
 * Owns a single long-lived {@link MergeConflictMetricsCalculation} and accumulates the
 * {@link MergeConflictMetricsResult} it produces for each merge attempt.
 *
 * <p>
 * Driven by {@link tools.vitruv.framework.vsum.metrics.MetricsPropagationListener} through
 * {@link #computeMetrics(ReplayResult)}. Accumulated results are retrieved and cleared via
 * {@link #drain()}.
 */
public class MergeConflictMetricsBuffer extends AbstractMetricsBuffer<ReplayResult, MergeConflictMetricsResult> {

    private final MergeConflictMetricsCalculation mergeConflictMetrics;

    public MergeConflictMetricsBuffer() {
        this.mergeConflictMetrics = new MergeConflictMetricsCalculation();
    }

    /**
     * @param replayResult the semantic pre-check analysis for the merge attempt, or {@code null}
     *                     when none was performed (e.g. a fast-forward merge).
     */
    @Override
    protected MergeConflictMetricsResult compute(ReplayResult replayResult) {
        return mergeConflictMetrics.computeMetrics(replayResult);
    }

    @Override
    protected String resultDescription() {
        return "merge quality metrics result(s)";
    }
}
