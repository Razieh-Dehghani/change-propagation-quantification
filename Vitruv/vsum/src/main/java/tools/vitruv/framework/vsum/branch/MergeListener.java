package tools.vitruv.framework.vsum.branch;

import tools.vitruv.framework.vsum.branch.data.ModelMergeResult;
import tools.vitruv.framework.vsum.branch.data.ReplayResult;

/** Listener for the outcome of merge attempts performed by a {@link MergeManager}. */
public interface MergeListener {

  /**
   * Called after a merge attempt finishes, regardless of outcome (success, fast-forward,
   * conflict, or failure).
   *
   * @param mergeResult  the outcome of the merge attempt, must not be <code>null</code>.
   * @param replayResult the semantic pre-check analysis for this attempt, or
   *                     <code>null</code> when none was performed (e.g. a fast-forward
   *                     merge, which never reaches the pre-check).
   */
  void finishedMergeAttempt(ModelMergeResult mergeResult, ReplayResult replayResult);
}
