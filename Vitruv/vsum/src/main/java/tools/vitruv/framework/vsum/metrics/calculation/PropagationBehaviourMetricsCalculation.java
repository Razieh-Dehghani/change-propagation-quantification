package tools.vitruv.framework.vsum.metrics.calculation;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.LogManager;
import org.eclipse.emf.ecore.EObject;

import tools.vitruv.change.atomic.EChange;
import tools.vitruv.change.composite.description.PropagatedChange;
import tools.vitruv.change.composite.description.VitruviusChange;
import tools.vitruv.change.propagation.ChangePropagationObserver;
import tools.vitruv.change.propagation.ChangePropagationSpecification;
import tools.vitruv.framework.vsum.helper.ReactionChangeDetector;
import tools.vitruv.framework.vsum.metrics.data.PropagationBehaviourMetricsResult;

/**
 * Computes propagation behaviour metrics (original vs consequential change count, 
 * executed CPR count, impact scope, propagation depth) and returns them as a 
 * {@link PropagationBehaviourMetricsResult}.
 *
 * <p>
 * Driven by {@link tools.vitruv.framework.vsum.metrics.storage.PropagationBehaviourMetricsBuffer}.
 */
public class PropagationBehaviourMetricsCalculation implements ChangePropagationObserver {

    private int CPRCounter;

    private static final Logger LOGGER = LogManager.getLogger(PropagationBehaviourMetricsCalculation.class);

    public PropagationBehaviourMetricsCalculation() {
    }

    /**
     * Computes the propagation behaviour metrics for one finished propagation and returns them as
     * a new {@link PropagationBehaviourMetricsResult}.
     *
     * <p>
     * Reads and resets {@code CPRCounter}, which this instance accumulates via
     * {@link #changePropagationStarted} while registered as a {@code ChangePropagationObserver} on
     * the virtual model; this instance must be that same registered instance, or
     * {@code executedCPRCount} stays 0.
     *
     * @param propagatedChanges the changes produced by the propagation.
     */
    public PropagationBehaviourMetricsResult computeMetrics(Iterable<PropagatedChange> propagatedChanges) {
        LocalDateTime calcStart = LocalDateTime.now();

        LOGGER.debug("Computing prop behaviour metrics");

        int executedCPRCount;
        synchronized (this) {
            executedCPRCount = CPRCounter;
            CPRCounter = 0;
        }
        int[] ogConsChangeCount = computeOgConsChangeCount(propagatedChanges);
        int originalChangeCount = ogConsChangeCount[0];
        int consequentialChangeCount = ogConsChangeCount[1];
        float impactScope = computeImpactScope(originalChangeCount, consequentialChangeCount);
        int propagationDepth = computePropagationDepth(propagatedChanges);

        LocalDateTime calcStop = LocalDateTime.now();

        return new PropagationBehaviourMetricsResult(
            calcStart, calcStop, originalChangeCount, consequentialChangeCount,
            executedCPRCount, impactScope, propagationDepth
        );

    }


    // ---- Original vs Consequential Change Count ----
    private int[] computeOgConsChangeCount(Iterable<PropagatedChange> propagatedChanges) {
        int originalCount = 0;
        int consequentialCount = 0; 
        List<PropagatedChange> pcList = new ArrayList<>();
        propagatedChanges.forEach(pcList::add);

        Set<Object> reactionChanges = ReactionChangeDetector.collectReactionEChanges(pcList);
        
        for (PropagatedChange pc : pcList) {
            if (!ReactionChangeDetector.isReaction(pc, reactionChanges)) {
                VitruviusChange<EObject> original = pc.getOriginalChange();
                if (original != null) {
                    List<EChange<EObject>> ogChanges = original.getEChanges();
                    originalCount += ogChanges.size();
                }
            }
            
            VitruviusChange<EObject> consequential = pc.getConsequentialChanges();
            if (consequential != null ) {
                List<EChange<EObject>> consChanges = consequential.getEChanges();
                consequentialCount += consChanges.size();
            }
        }

        LOGGER.debug("OriginalConsequentailChangeCount={}", originalCount +  "/" +  consequentialCount);
        return new int[] {originalCount, consequentialCount}; 
        
    }

    // ---- Impact Scope ----
    private float computeImpactScope(int originalCount, int consequentialCount) {
        int totalCount = originalCount + consequentialCount;
        float impactScope = totalCount == 0 ? 0f : (float) consequentialCount / totalCount;
        LOGGER.debug("impactScope={}", impactScope);
        return impactScope;
    }

    // ---- Propagation Depth ----
    private int computePropagationDepth(Iterable<PropagatedChange> propagatedChanges) {
        IdentityHashMap<EChange<EObject>, PropagatedChange> producedBy = new IdentityHashMap<>();

        // Map parent to each change
        for (PropagatedChange pc: propagatedChanges) {
            VitruviusChange<EObject> cons = pc.getConsequentialChanges();
            if (cons == null) {
                continue;
            }

            for (EChange<EObject> consChange : cons.getEChanges()) {
                producedBy.put(consChange, pc);
            }
        }

        IdentityHashMap<PropagatedChange, PropagatedChange> parentOf = new IdentityHashMap<>();

        // Check if original change only has one parent to ensure distinct path
        for (PropagatedChange pc : propagatedChanges) {
            VitruviusChange<EObject> original = pc.getOriginalChange();
            if (original == null) {
                continue;
            }
            List<EChange<EObject>> ogChanges = original.getEChanges();

            if (ogChanges.isEmpty()) {
                continue;
            }

            PropagatedChange parent = producedBy.get(ogChanges.get(0));
            if (parent == null) {
                continue;
            }

            boolean allSameParent = true;
            for (EChange<EObject> ogChange : ogChanges) {
                if (producedBy.get(ogChange) != parent) {
                    allSameParent = false;
                    break;
                }
            }

            if (allSameParent) {
                parentOf.put(pc, parent);
            }
        }

        // Walk back parent-child chain to find maximal depth
        int maxDepth = 0;
        for (PropagatedChange pc : propagatedChanges) {
            int depth = 0;
            PropagatedChange current = pc;
            while (parentOf.containsKey(current)) {
                current = parentOf.get(current);
                depth++;
            }
            maxDepth = Math.max(maxDepth, depth);
        }

        LOGGER.debug("propagationDepth={}", maxDepth);
        return maxDepth;
    }

    @Override
    public void objectCreated(EObject createdObject) {}

    // --- Executed Consistency Preservation Rules Counter ----
    @Override
    public synchronized void changePropagationStarted(ChangePropagationSpecification specification, EChange<EObject> change) {
        CPRCounter ++; 
    }

    @Override
    public void changePropagationStopped(ChangePropagationSpecification specification, EChange<EObject> change) {}
}
