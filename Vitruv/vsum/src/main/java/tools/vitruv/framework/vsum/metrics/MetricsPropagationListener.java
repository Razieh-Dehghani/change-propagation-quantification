package tools.vitruv.framework.vsum.metrics;


import tools.vitruv.change.atomic.uuid.Uuid;
import tools.vitruv.change.composite.description.PropagatedChange;
import tools.vitruv.change.composite.description.VitruviusChange;
import tools.vitruv.change.composite.propagation.ChangePropagationListener;
import tools.vitruv.framework.vsum.branch.MergeListener;
import tools.vitruv.framework.vsum.branch.data.ModelMergeResult;
import tools.vitruv.framework.vsum.branch.data.ReplayResult;
import tools.vitruv.framework.vsum.metrics.data.MergeConflictMetricsResult;
import tools.vitruv.framework.vsum.metrics.storage.BasicMetricsBuffer;
import tools.vitruv.framework.vsum.metrics.storage.ConsistencyOutcomeMetricsBuffer;
import tools.vitruv.framework.vsum.metrics.storage.MergeAttemptMetricsBuffer;
import tools.vitruv.framework.vsum.metrics.storage.MergeConflictMetricsBuffer;
import tools.vitruv.framework.vsum.metrics.storage.PropagationBehaviourMetricsBuffer;
import tools.vitruv.framework.vsum.metrics.data.MergeAttemptMetricsResult;

/**
 * Implements {@link ChangePropagationListener} to observe change propagations and
 * {@link MergeListener} to observe merge attempts, and routes each event to the buffer(s)
 * responsible for the corresponding metric category.
 *
 * <p>
 * On {@link #startedChangePropagation}/{@link #finishedChangePropagation}, the basic and
 * propagation-behaviour metrics are computed for that propagation. On
 * {@link #finishedMergeAttempt}, both the merge-attempt metrics and the merge-conflict metrics
 * are computed for that merge attempt, from the {@link ModelMergeResult} and {@link ReplayResult}
 * delivered together in that single call. Register an instance as a
 * {@code ChangePropagationListener} on the virtual model and as a {@code MergeListener} via
 * {@code MergeManager#addMergeListener} to receive both kinds of events.
 *
 * <p>
 * Each buffer accumulates the results it computes and exposes them via its own {@code drain()}
 * method
 */
public class MetricsPropagationListener implements ChangePropagationListener, MergeListener {

  /** Populated on every change propagation. */
  private final BasicMetricsBuffer basicMetricsBuffer;
  /** Populated on every merge attempt via {@link #finishedMergeAttempt}. */
  private final MergeConflictMetricsBuffer mergeConflictMetricsBuffer;
  /** Populated on every merge attempt via {@link #finishedMergeAttempt}. */
  private final MergeAttemptMetricsBuffer mergeAttemptMetricsBuffer;
  /** Populated on every change propagation. */
  private final PropagationBehaviourMetricsBuffer propBehaviourMetricsBuffer;
  /** Populated on every change propagation. */
  private final ConsistencyOutcomeMetricsBuffer consistencyOutcomeMetricsBuffer;

  /**
   * @param basicMetricsBuffer          receives every change propagation.
   * @param mergeConflictMetricsBuffer   receives every merge attempt.
   * @param mergeAttemptMetricsBuffer    receives every merge attempt.
   * @param propBehaviourMetricsBuffer   receives every change propagation.
   * @param consistencyOutcomeMetricsBuffer receives every change propagation.
   */
  public MetricsPropagationListener(
      BasicMetricsBuffer basicMetricsBuffer,
      MergeConflictMetricsBuffer mergeConflictMetricsBuffer,
      MergeAttemptMetricsBuffer mergeAttemptMetricsBuffer,
      PropagationBehaviourMetricsBuffer propBehaviourMetricsBuffer,
      ConsistencyOutcomeMetricsBuffer consistencyOutcomeMetricsBuffer) {
    this.basicMetricsBuffer = basicMetricsBuffer;
    this.mergeConflictMetricsBuffer = mergeConflictMetricsBuffer;
    this.mergeAttemptMetricsBuffer = mergeAttemptMetricsBuffer;
    this.propBehaviourMetricsBuffer = propBehaviourMetricsBuffer;
    this.consistencyOutcomeMetricsBuffer = consistencyOutcomeMetricsBuffer;
  }

  /**
   * Records a single completed merge attempt as a {@link MergeAttemptMetricsResult} and, from
   * the same call, a {@link MergeConflictMetricsResult}.
   *
   * <p>Registered on a {@code MergeManager} via {@code addMergeListener(this)}. Both results are
   * computed here, atomically with the merge attempt itself, rather than relayed through
   * {@link #finishedChangePropagation} as a merge attempt does not reliably trigger a propagation
   * (a {@code FAILED} merge or a no-op {@code FAST_FORWARD} may trigger none at all)
   *
   * @param mergeResult  the outcome of the merge attempt, must not be null.
   * @param replayResult the semantic pre-check analysis for this attempt, or {@code null} when
   *                     none was performed (e.g. a fast-forward merge).
   */
  @Override
  public synchronized void finishedMergeAttempt(ModelMergeResult mergeResult, ReplayResult replayResult) {
    mergeAttemptMetricsBuffer.computeMetrics(mergeResult);
    mergeConflictMetricsBuffer.computeMetrics(replayResult);
  }

  /**
   * Captures the before-propagation snapshot needed by {@link #basicMetricsBuffer} ahead of the
   * matching {@link #finishedChangePropagation} call.
   *
   * @param changeToPropagate the change about to be propagated; unused beyond satisfying the
   *                          {@link ChangePropagationListener} contract.
   */
  @Override
  public synchronized void startedChangePropagation(VitruviusChange<Uuid> changeToPropagate) {
    basicMetricsBuffer.onChangePropagationStart();
  }

  /**
   * Computes the basic and propagation-behaviour metrics for one finished propagation and
   * appends the results to their respective buffers.
   *
   * @param propagatedChanges the changes produced by the propagation.
   */
  @Override
  public synchronized void finishedChangePropagation(Iterable<PropagatedChange> propagatedChanges) {
    basicMetricsBuffer.computeMetrics(propagatedChanges);
    propBehaviourMetricsBuffer.computeMetrics(propagatedChanges);
    consistencyOutcomeMetricsBuffer.computeMetrics(propagatedChanges);
  }
}
