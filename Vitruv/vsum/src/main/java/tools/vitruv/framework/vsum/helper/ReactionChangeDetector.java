package tools.vitruv.framework.vsum.helper;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.eclipse.emf.ecore.EObject;
import tools.vitruv.change.atomic.EChange;
import tools.vitruv.change.composite.description.PropagatedChange;
import tools.vitruv.change.composite.description.VitruviusChange;

/**
 * Distinguishes user-initiated {@link PropagatedChange}s from consequential ones within a single
 * change-propagation batch.
 *
 * <p>The Vitruvius propagator reuses the same {@code EChange} object instances for both the
 * {@code consequentialChanges} composite of one round and the {@code originalChange} composite
 * of the next, so an identity check is sufficient to detect reaction changes.
 */
public final class ReactionChangeDetector {

  private ReactionChangeDetector() {}

  /**
   * Collects every {@code EChange} that appears in the {@code consequentialChanges} of any
   * {@link PropagatedChange} in the given batch. These represent reaction / consistency-
   * preservation output and, per the identity guarantee above, also identify which later
   * {@code originalChange}s are themselves reactions.
   */
  public static Set<Object> collectReactionEChanges(Iterable<PropagatedChange> propagatedChanges) {
    Set<Object> reactionEChanges = Collections.newSetFromMap(new IdentityHashMap<>());
    for (PropagatedChange pc : propagatedChanges) {
      VitruviusChange<EObject> consequential = pc.getConsequentialChanges();
      if (consequential != null) {
        reactionEChanges.addAll(consequential.getEChanges());
      }
    }
    return reactionEChanges;
  }

  /**
   * Returns true if {@code pc}'s original change is itself a reaction, i.e. every one of its
   * {@code EChange}s already appeared as a consequential change earlier in the batch.
   *
   * @param reactionEChanges the set produced by {@link #collectReactionEChanges}
   */
  public static boolean isReaction(PropagatedChange pc, Set<Object> reactionEChanges) {
    VitruviusChange<EObject> original = pc.getOriginalChange();
    if (original == null) {
      return false;
    }
    List<EChange<EObject>> eChanges = original.getEChanges();
    return !eChanges.isEmpty() && reactionEChanges.containsAll(eChanges);
  }
}
