package tools.vitruv.framework.vsum.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.eclipse.emf.ecore.EObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import tools.vitruv.change.atomic.EChange;
import tools.vitruv.change.atomic.root.RootEChange;
import tools.vitruv.change.composite.description.PropagatedChange;
import tools.vitruv.change.composite.description.VitruviusChange;
import tools.vitruv.change.propagation.ChangePropagationSpecification;
import tools.vitruv.framework.vsum.metrics.calculation.PropagationBehaviourMetricsCalculation;
import tools.vitruv.framework.vsum.metrics.data.PropagationBehaviourMetricsResult;
import tools.vitruv.framework.vsum.metrics.storage.PropagationBehaviourMetricsBuffer;

/**
 * Unit tests for the metric calculations in {@link PropagationBehaviourMetricsCalculation}, exercised through
 * {@link PropagationBehaviourMetricsBuffer}.
 *
 * <p>Methods are tested through the public API:
 * {@link PropagationBehaviourMetricsCalculation#computeMetrics} returns a 
 * {@link PropagationBehaviourMetricsResult} which is then asserted on directly.
 */
public class PropagationBehaviourMetricsTest {

    private PropagationBehaviourMetricsBuffer buffer;
    private PropagationBehaviourMetricsCalculation calculator; 

    @BeforeEach
    void setUp() {
        calculator = new PropagationBehaviourMetricsCalculation();
        buffer = new PropagationBehaviourMetricsBuffer(calculator);
    }

    // ---- Helpers ----

    /** Runs the given changes through the buffer and returns the most recently computed result. */
    private PropagationBehaviourMetricsResult propagate(Iterable<PropagatedChange> changes) {
        buffer.computeMetrics(changes);
        List<PropagationBehaviourMetricsResult> results = buffer.drain();
        return results.get(results.size() - 1);
    }

    /** Mocks a {@link PropagatedChange} with the given original and consequential changes. */
    private PropagatedChange propagatedChange(VitruviusChange<EObject> original,
                                              VitruviusChange<EObject> consequential) {
        PropagatedChange pc = mock(PropagatedChange.class);
        when(pc.getOriginalChange()).thenReturn(original);
        when(pc.getConsequentialChanges()).thenReturn(consequential);
        return pc;
    }

    /** Mocks a {@link RootEChange} identified by the given URI. */
    @SuppressWarnings("unchecked")
    private RootEChange<EObject> rootChange(String uri) {
        RootEChange<EObject> change = mock(RootEChange.class);
        when(change.getUri()).thenReturn(uri);
        return change;
    }

    /** Mocks a {@link VitruviusChange} wrapping the given list of eChanges. */
    @SuppressWarnings("unchecked")
    private VitruviusChange<EObject> vitruviusChange(List<EChange<EObject>> changes) {
        VitruviusChange<EObject> vc = mock(VitruviusChange.class);
        when(vc.getEChanges()).thenReturn(changes);
        return vc;
    }

    /** Mocks a {@link ChangePropagationSpecification}. */
    private ChangePropagationSpecification propagationSpecification() {
        return mock(ChangePropagationSpecification.class);
    }

    // ---- Original Consequential Change Count ----

    @Nested
    @DisplayName("calculateOriginalConsequentialChangeCount")
    class ogConsChangeCountTests {

        @Test
        @DisplayName("empty propagated changes yield OCC of 0/0")
        void emptyChanges_yieldsZero() {
          PropagationBehaviourMetricsResult result = propagate(List.of());
          assertEquals(0, result.originalChangeCount());  
          assertEquals(0, result.consequentialChangeCount());
        }

        @Test
        @DisplayName("one original, no cons change yields OCC of 1/0")
        void oneOriginalChange_yieldsOneZero() {
            EChange<EObject> change = rootChange("file://model.ecore");
            PropagatedChange pc = propagatedChange(vitruviusChange(List.of(change)), null);
            PropagationBehaviourMetricsResult result = propagate(List.of(pc));
            assertEquals(1, result.originalChangeCount());
            assertEquals(0, result.consequentialChangeCount());
        }

        @Test
        @DisplayName("one original, one cons change yields OCC of 1/1")
        void consquentialChange_counted() {
            EChange<EObject> originalChange = rootChange("file://original.ecore");
            EChange<EObject> consequentialChange = rootChange("file://consequential.ecore");
            PropagatedChange pc = propagatedChange(
                vitruviusChange(List.of(originalChange)),
                vitruviusChange(List.of(consequentialChange)));
            PropagationBehaviourMetricsResult result = propagate(List.of(pc));
            assertEquals(1, result.originalChangeCount());
            assertEquals(1, result.consequentialChangeCount());
        }

        @Test
        @DisplayName("counts are summed across multiple propagated changes")
        void multiplePropagatedChanges_summed() {
            PropagatedChange pc1 = propagatedChange(
                vitruviusChange(List.of(rootChange("file://a.ecore"), rootChange("file://b.ecore"))),
                vitruviusChange(List.of(rootChange("file://c.ecore"))));
            PropagatedChange pc2 = propagatedChange(
                vitruviusChange(List.of(rootChange("file://d.ecore"))),
                null);

            PropagationBehaviourMetricsResult result = propagate(List.of(pc1, pc2));
            assertEquals(3, result.originalChangeCount());
            assertEquals(1, result.consequentialChangeCount());
        }

        @Test
        @DisplayName("original change with no eChanges contributes zero")
        void emptyOriginalEChangesList_contributesZero() {
            PropagatedChange pc = propagatedChange(vitruviusChange(List.of()), null);
            PropagationBehaviourMetricsResult result = propagate(List.of(pc));
            assertEquals(0, result.originalChangeCount());
            assertEquals(0, result.consequentialChangeCount());
        }

        @Test
        @DisplayName("consequential change with no eChanges contributes zero")
        void emptyConsequentialEChangesList_contributesZero() {
            EChange<EObject> originalChange = rootChange("file://original.ecore");
            PropagatedChange pc = propagatedChange(
                vitruviusChange(List.of(originalChange)),
                vitruviusChange(List.of()));
            PropagationBehaviourMetricsResult result = propagate(List.of(pc));
            assertEquals(1, result.originalChangeCount());
            assertEquals(0, result.consequentialChangeCount());
        }

        @Test
        @DisplayName("an original change that is itself a reaction is excluded from the original count")
        void reactionOriginalChange_excludedFromCount() {
            EChange<EObject> triggeringChange = rootChange("file://trigger.ecore");
            EChange<EObject> reactionChange = rootChange("file://reaction.ecore");

            PropagatedChange triggeringPc = propagatedChange(
                vitruviusChange(List.of(triggeringChange)),
                vitruviusChange(List.of(reactionChange)));
            PropagatedChange reactionPc = propagatedChange(
                vitruviusChange(List.of(reactionChange)),
                null);

            PropagationBehaviourMetricsResult result = propagate(List.of(triggeringPc, reactionPc));
            assertEquals(1, result.originalChangeCount());
            assertEquals(1, result.consequentialChangeCount());
        }


        @Test
        @DisplayName("counts do not leak state between successive computeMetrics calls")
        void successiveCalls_doNotAccumulate() {
            EChange<EObject> change = rootChange("file://model.ecore");
            PropagatedChange pc = propagatedChange(vitruviusChange(List.of(change)), null);
            propagate(List.of(pc));

            PropagationBehaviourMetricsResult second = propagate(List.of());
            assertEquals(0, second.originalChangeCount());
            assertEquals(0, second.consequentialChangeCount());
        }
    }

    // ---- Executed CPR Count ----

    @Nested
    @DisplayName("calculateExecutedCPRCount")
    class executedCPRCountTests {

        @Test
        @DisplayName("empty propagated changes yields ECC of 0")
        void emptyChanges_yieldsZero() {
            PropagationBehaviourMetricsResult result = propagate(List.of());
            assertEquals(0, result.executedCPRCount());
        }

        @Test
        @DisplayName("one changePropagationStarted call yields ECC of 1")
        void oneStartedPropagation_yieldsOne() {
            calculator.changePropagationStarted(propagationSpecification(), rootChange("file://a.ecore"));
            PropagationBehaviourMetricsResult result = propagate(List.of());
            assertEquals(1, result.executedCPRCount());
        }

        @Test
        @DisplayName("multiple changePropagationStarted calls are all counted")
        void multipleStartedPropagations_countedCorrectly() {
            calculator.changePropagationStarted(propagationSpecification(), rootChange("file://a.ecore"));
            calculator.changePropagationStarted(propagationSpecification(), rootChange("file://b.ecore"));
            calculator.changePropagationStarted(propagationSpecification(), rootChange("file://c.ecore"));
            PropagationBehaviourMetricsResult result = propagate(List.of());
            assertEquals(3, result.executedCPRCount());
        }

        @Test //TODO
        @DisplayName("changePropagationStopped does not affect the executed CPR count")
        void changePropagationStopped_doesNotAffectCount() {
            EChange<EObject> change = rootChange("file://a.ecore");
            calculator.changePropagationStarted(propagationSpecification(), change);
            calculator.changePropagationStopped(propagationSpecification(), change);
            PropagationBehaviourMetricsResult result = propagate(List.of());
            assertEquals(1, result.executedCPRCount());
        }

        @Test
        @DisplayName("the counter resets to zero after each computeMetrics call")
        void counterResets_afterComputeMetrics() {
            calculator.changePropagationStarted(propagationSpecification(), rootChange("file://a.ecore"));
            calculator.changePropagationStarted(propagationSpecification(), rootChange("file://b.ecore"));
            PropagationBehaviourMetricsResult first = propagate(List.of());
            assertEquals(2, first.executedCPRCount());

            PropagationBehaviourMetricsResult second = propagate(List.of());
            assertEquals(0, second.executedCPRCount());
        }

        @Test
        @DisplayName("executed CPR count is independent of the propagated changes content")
        void executedCPRCount_independentOfPropagatedChangesContent() {
            calculator.changePropagationStarted(propagationSpecification(), rootChange("file://a.ecore"));
            calculator.changePropagationStarted(propagationSpecification(), rootChange("file://b.ecore"));

            EChange<EObject> change = rootChange("file://c.ecore");
            PropagatedChange pc = propagatedChange(vitruviusChange(List.of(change)), null);

            PropagationBehaviourMetricsResult result = propagate(List.of(pc));
            assertEquals(2, result.executedCPRCount());
        }
    }

    // ---- Impact Scope ----

    @Nested
    @DisplayName("calculateImpactScope")
    class ImpactScopeTests {

        @Test
        @DisplayName("empty propagated changes yields IS of 0")
        void emptyChanges_yieldsZero() {
            PropagationBehaviourMetricsResult result = propagate(List.of());
            assertEquals(0, result.impactScope());
        }

        @Test
        @DisplayName("one original, no cons change yields IS of 0")
        void oneOriginalChange_yieldsZero() {
            EChange<EObject> change = rootChange("file://model.ecore");
            PropagatedChange pc = propagatedChange(vitruviusChange(List.of(change)), null);
            PropagationBehaviourMetricsResult result = propagate(List.of(pc));
            assertEquals(0, result.impactScope());
        }

        @Test
        @DisplayName("one original, one cons change yields IS of 0.5")
        void consquentialChange_counted() {
            EChange<EObject> originalChange = rootChange("file://original.ecore");
            EChange<EObject> consequentialChange = rootChange("file://consequential.ecore");
            PropagatedChange pc = propagatedChange(
                vitruviusChange(List.of(originalChange)),
                vitruviusChange(List.of(consequentialChange)));
            PropagationBehaviourMetricsResult result = propagate(List.of(pc));
            assertEquals(0.5, result.impactScope());
        }

        @Test
        @DisplayName("counts are summed across multiple propagated changes")
        void multiplePropagatedChanges_summed() {
            PropagatedChange pc1 = propagatedChange(
                vitruviusChange(List.of(rootChange("file://a.ecore"), rootChange("file://b.ecore"))),
                vitruviusChange(List.of(rootChange("file://c.ecore"))));
            PropagatedChange pc2 = propagatedChange(
                vitruviusChange(List.of(rootChange("file://d.ecore"))),
                null);

            PropagationBehaviourMetricsResult result = propagate(List.of(pc1, pc2));
            // original = 3, consequential = 1 -> 1/4
            assertEquals(1.0 / 4.0, result.impactScope());
        }

        @Test
        @DisplayName("a null original change is skipped, not treated as an error")
        void originalChangeIsNull_stillCountsConsequential() {
            PropagatedChange pc = propagatedChange(null,
                vitruviusChange(List.of(rootChange("file://a.ecore"))));
            PropagationBehaviourMetricsResult result = propagate(List.of(pc));
            assertEquals(1.0, result.impactScope());
        }
    }

    // ---- Propagation Depth ----

    @Nested
    @DisplayName("calculatePropagationDepth")
    class PropagationDepthTests {

        @Test
        @DisplayName("empty propagated changes yields PD of 0")
        void emptyChanges_yieldsZero() {
            PropagationBehaviourMetricsResult result = propagate(List.of());
            assertEquals(0, result.propagationDepth());
        }

        @Test
        @DisplayName("a single propagated change with no parent yields PD of 0")
        void singleChangeNoParent_yieldsZero() {
            EChange<EObject> change = rootChange("file://a.ecore");
            PropagatedChange pc = propagatedChange(vitruviusChange(List.of(change)), null);
            PropagationBehaviourMetricsResult result = propagate(List.of(pc));
            assertEquals(0, result.propagationDepth());
        }

        @Test
        @DisplayName("a two-level chain (root -> reaction) yields PD of 1")
        void twoLevelChain_yieldsDepthOne() {
            EChange<EObject> triggering = rootChange("file://trigger.ecore");
            EChange<EObject> reaction = rootChange("file://reaction.ecore");

            PropagatedChange rootPc = propagatedChange(
                vitruviusChange(List.of(triggering)),
                vitruviusChange(List.of(reaction)));
            // childPc's original change IS the exact EChange instance produced as rootPc's
            // consequential change, so childPc is chained one level below rootPc.
            PropagatedChange childPc = propagatedChange(vitruviusChange(List.of(reaction)), null);

            PropagationBehaviourMetricsResult result = propagate(List.of(rootPc, childPc));
            assertEquals(1, result.propagationDepth());
        }

        @Test
        @DisplayName("a three-level chain yields PD of 2")
        void threeLevelChain_yieldsDepthTwo() {
            EChange<EObject> a = rootChange("file://a.ecore");
            EChange<EObject> b = rootChange("file://b.ecore");
            EChange<EObject> c = rootChange("file://c.ecore");

            PropagatedChange pc1 = propagatedChange(vitruviusChange(List.of(a)), vitruviusChange(List.of(b)));
            PropagatedChange pc2 = propagatedChange(vitruviusChange(List.of(b)), vitruviusChange(List.of(c)));
            PropagatedChange pc3 = propagatedChange(vitruviusChange(List.of(c)), null);

            PropagationBehaviourMetricsResult result = propagate(List.of(pc1, pc2, pc3));
            assertEquals(2, result.propagationDepth());
        }

        @Test
        @DisplayName("an original change assembled from two different parents breaks the chain")
        void originalChangesFromDifferentParents_breaksChain() {
            EChange<EObject> fromPc1 = rootChange("file://from-pc1.ecore");
            EChange<EObject> fromPc2 = rootChange("file://from-pc2.ecore");

            PropagatedChange pc1 = propagatedChange(
                vitruviusChange(List.of(rootChange("file://a.ecore"))),
                vitruviusChange(List.of(fromPc1)));
            PropagatedChange pc2 = propagatedChange(
                vitruviusChange(List.of(rootChange("file://b.ecore"))),
                vitruviusChange(List.of(fromPc2)));
            // pc3's original changes were produced by two different parents (pc1 and pc2), so
            // allSameParent is false and pc3 is not considered chained to either.
            PropagatedChange pc3 = propagatedChange(vitruviusChange(List.of(fromPc1, fromPc2)), null);

            PropagationBehaviourMetricsResult result = propagate(List.of(pc1, pc2, pc3));
            assertEquals(0, result.propagationDepth());
        }

        @Test
        @DisplayName("PD is the maximum depth across independent chains")
        void independentChainsOfDifferentDepths_yieldsMax() {
            EChange<EObject> a2 = rootChange("file://a2.ecore");
            PropagatedChange pcA1 = propagatedChange(
                vitruviusChange(List.of(rootChange("file://a0.ecore"))),
                vitruviusChange(List.of(a2)));
            PropagatedChange pcA2 = propagatedChange(vitruviusChange(List.of(a2)), null);

            EChange<EObject> b1 = rootChange("file://b1.ecore");
            EChange<EObject> b2 = rootChange("file://b2.ecore");
            PropagatedChange pcB1 = propagatedChange(
                vitruviusChange(List.of(rootChange("file://b0.ecore"))),
                vitruviusChange(List.of(b1)));
            PropagatedChange pcB2 = propagatedChange(vitruviusChange(List.of(b1)), vitruviusChange(List.of(b2)));
            PropagatedChange pcB3 = propagatedChange(vitruviusChange(List.of(b2)), null);

            PropagationBehaviourMetricsResult result = propagate(List.of(pcA1, pcA2, pcB1, pcB2, pcB3));
            assertEquals(2, result.propagationDepth());
        }

        @Test
        @DisplayName("a propagated change with no original eChanges is skipped without error")
        void emptyOriginalEChangesList_skipped() {
            PropagatedChange pc = propagatedChange(vitruviusChange(List.of()), null);
            PropagationBehaviourMetricsResult result = propagate(List.of(pc));
            assertEquals(0, result.propagationDepth());
        }
    }
}
