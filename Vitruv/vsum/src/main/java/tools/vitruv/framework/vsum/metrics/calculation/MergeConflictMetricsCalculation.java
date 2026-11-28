package tools.vitruv.framework.vsum.metrics.calculation;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

import tools.vitruv.framework.vsum.branch.data.ReplayResult;
import tools.vitruv.framework.vsum.metrics.data.MergeConflictMetricsResult;

/**
 * Computes merge-quality metrics (conflict density, merge success rate and 
 * semantic conflict count) and returns them as a {@link MergeConflictMetricsResult}.
 *
 * <p>
 * Driven by
 * {@link tools.vitruv.framework.vsum.metrics.MetricsPropagationListener}.
 */
public class MergeConflictMetricsCalculation {

  /**
   * Computes the replay-derived merge-quality metrics and writes them into {@code result}.
   * Driven by {@link tools.vitruv.framework.vsum.metrics.MetricsPropagationListener} once per
   * change propagation.
   *
   * @param replayResult      the result of
   *                          {@code SemanticConflictDetector.analyzeBranches};
   *                          {@code null} when no branch analysis was performed
   *                          (non-merge scenario).
   */
  public MergeConflictMetricsResult computeMetrics(ReplayResult replayResult) {
      LocalDateTime calcStart = LocalDateTime.now();
      float conflictDensity = computeConflictDensity(replayResult);
      float mergeSuccessRate = computeMergeSuccessRate(replayResult);
      int semanticConflictCount = computeSemanticConflictCount(replayResult);

      LocalDateTime calcStop = LocalDateTime.now();

      return new MergeConflictMetricsResult(
        calcStart, calcStop, conflictDensity, mergeSuccessRate, semanticConflictCount
      );
    }

  // ---- Conflict Density ----
  private float computeConflictDensity(ReplayResult replayResult) {
    if (replayResult == null) {
      return (float) -1.0;
    }
    Set<String> union = new HashSet<>();
    replayResult.getChangesOnA().stream()
        .map(e -> e.getElementUuid() + "#" + e.getFeature())
        .forEach(union::add);
    replayResult.getChangesOnB().stream()
        .map(e -> e.getElementUuid() + "#" + e.getFeature())
        .forEach(union::add);
    int totalChanges = union.size();
    if (totalChanges == 0) {
      return (float) 0.0;
    }
    return (float) replayResult.getConflicts().size() / totalChanges;
  }

  // ---- Merge Success Rate ----
  private float computeMergeSuccessRate(ReplayResult replayResult) {
    if (replayResult == null) {
      return -1;
    }

    // Build (elementUuid + "#" + feature) key sets per branch
    Set<String> keysOnA = replayResult.getChangesOnA().stream()
        .map(e -> e.getElementUuid() + "#" + e.getFeature())
        .collect(Collectors.toSet());
    Set<String> keysOnB = replayResult.getChangesOnB().stream()
        .map(e -> e.getElementUuid() + "#" + e.getFeature())
        .collect(Collectors.toSet());

    // Build conflict key set
    Set<String> conflictKeys = replayResult.getConflicts().stream()
        .map(c -> c.getElementUuid() + "#" + c.getFeature())
        .collect(Collectors.toSet());

    // Classify operations
    Set<String> onlyOnA = new HashSet<>(keysOnA);
    onlyOnA.removeAll(keysOnB); // changes only on A, not on B

    Set<String> onlyOnB = new HashSet<>(keysOnB);
    onlyOnB.removeAll(keysOnA); // changes only on B, not on A

    Set<String> ABIntersection = new HashSet<>(keysOnA);
    ABIntersection.retainAll(keysOnB); // changes on both A and B intersection

    int mFf = onlyOnA.size() + onlyOnB.size();
    // changes on both A and B without conflict
    int mSucc = (int) ABIntersection.stream().filter(k -> !conflictKeys.contains(k)).count();
    int mConflict = conflictKeys.size();

    int total = mSucc + mFf + mConflict;
    return total == 0 ? 0f : (float) (mSucc + mFf) / total;
  }

  // ---- Semantic Conflict Count ----
  private int computeSemanticConflictCount(ReplayResult replayResult) {
    if (replayResult != null) {
      return replayResult.getConflicts().size();
    }
    return -1;
  }

}
