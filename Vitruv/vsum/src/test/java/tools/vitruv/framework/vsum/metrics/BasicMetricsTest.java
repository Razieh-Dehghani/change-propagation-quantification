package tools.vitruv.framework.vsum.metrics;

import java.io.File;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import tools.vitruv.change.atomic.EChange;
import tools.vitruv.change.atomic.eobject.CreateEObject;
import tools.vitruv.change.atomic.root.RootEChange;
import tools.vitruv.change.composite.description.PropagatedChange;
import tools.vitruv.change.composite.description.VitruviusChange;
import tools.vitruv.change.atomic.uuid.Uuid;
import tools.vitruv.change.atomic.uuid.UuidResolver;
import tools.vitruv.framework.views.ViewSource;
import tools.vitruv.framework.vsum.branch.storage.EChangeToEntryConverter;
import tools.vitruv.framework.vsum.branch.storage.SemanticChangeBuffer;
import tools.vitruv.framework.vsum.branch.storage.SemanticChangeType;
import tools.vitruv.framework.vsum.metrics.calculation.BasicMetricsCalculation;
import tools.vitruv.framework.vsum.metrics.data.BasicMetricsResult;
import tools.vitruv.framework.vsum.metrics.storage.BasicMetricsBuffer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the metric calculations in {@link BasicMetricsCalculation}, exercised through
 * {@link BasicMetricsBuffer}.
 *
 * <p>Methods are tested through the public API:
 * {@link BasicMetricsCalculation#computeMetrics} returns a {@link BasicMetricsResult}
 * which is then asserted on directly.
 */
class BasicMetricsTest {

    private BasicMetricsBuffer buffer;

    @BeforeEach
    void setUp() {
        ViewSource viewSource = mock(ViewSource.class);
        when(viewSource.getViewSourceModels()).thenReturn(List.of());
        UuidResolver uuidResolver = mock(UuidResolver.class);
        EChangeToEntryConverter eChangeConverter = new EChangeToEntryConverter(uuidResolver);
        SemanticChangeBuffer semanticChangeBuffer = new SemanticChangeBuffer();
        buffer = new BasicMetricsBuffer(viewSource, eChangeConverter, semanticChangeBuffer);
    }

    // -------------Helpers-------------

    private BasicMetricsResult propagate(Iterable<PropagatedChange> changes) {
        buffer.onChangePropagationStart();
        buffer.computeMetrics(changes);
        List<BasicMetricsResult> results = buffer.drain();
        return results.get(results.size() - 1);
    }

    @SuppressWarnings("unchecked")
    private RootEChange<EObject> rootChange(String uri) {
        RootEChange<EObject> change = mock(RootEChange.class);
        when(change.getUri()).thenReturn(uri);
        return change;
    }

    @SuppressWarnings("unchecked")
    private VitruviusChange<EObject> vitruviusChange(List<EChange<EObject>> changes) {
        VitruviusChange<EObject> vc = mock(VitruviusChange.class);
        when(vc.getEChanges()).thenReturn(changes);
        return vc;
    }

    private PropagatedChange propagatedChange(VitruviusChange<EObject> original,
                                              VitruviusChange<EObject> consequential) {
        PropagatedChange pc = mock(PropagatedChange.class);
        when(pc.getOriginalChange()).thenReturn(original);
        when(pc.getConsequentialChanges()).thenReturn(consequential);
        return pc;
    }

    // -------------File Change Size-------------

    @Nested
    @DisplayName("calculateFileChangeSize")
    class FileChangeSizeTests {

        @Test
        @DisplayName("empty propagated changes yield FileChangeSize of 0")
        void emptyChanges_yieldsZero() {
            BasicMetricsResult result = propagate(List.of());
            assertEquals(0, result.fileChangeSize());
        }

        @Test
        @DisplayName("single change with one URI yields FileChangeSize of 1")
        void singleChange_oneUri_yieldsOne() {
            EChange<EObject> change = rootChange("file://model.ecore");
            PropagatedChange pc = propagatedChange(vitruviusChange(List.of(change)), null);
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(1, result.fileChangeSize());
        }

        @Test
        @DisplayName("two changes pointing to the same URI are deduplicated to FileChangeSize of 1")
        void twoChanges_sameUri_deduplicatesToOne() {
            String uri = "file://model.ecore";
            VitruviusChange<EObject> original = vitruviusChange(
                List.of(rootChange(uri), rootChange(uri)));
            PropagatedChange pc = propagatedChange(original, null);
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(1, result.fileChangeSize());
        }

        @Test
        @DisplayName("two changes with different URIs yield FileChangeSize of 2")
        void twoChanges_differentUris_yieldTwo() {
            VitruviusChange<EObject> original = vitruviusChange(
                List.of(rootChange("file://a.ecore"), rootChange("file://b.ecore")));
            PropagatedChange pc = propagatedChange(original, null);
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(2, result.fileChangeSize());
        }

        @Test
        @DisplayName("PropagatedChange with null original is skipped, yielding FileChangeSize of 0")
        void nullOriginal_isSkipped() {
            PropagatedChange pc = propagatedChange(null, null);
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(0, result.fileChangeSize());
        }

        @Test
        @DisplayName("URIs from multiple PropagatedChanges are deduplicated across all of them")
        void multipleChanges_urisDeduplicatedAcrossPropagatedChanges() {
            String sharedUri = "file://shared.ecore";
            PropagatedChange pc1 = propagatedChange(
                vitruviusChange(List.of(rootChange(sharedUri))), null);
            PropagatedChange pc2 = propagatedChange(
                vitruviusChange(List.of(rootChange(sharedUri), rootChange("file://other.ecore"))), null);
            BasicMetricsResult result = propagate(List.of(pc1, pc2));
            assertEquals(2, result.fileChangeSize());
        }

        @Test
        @DisplayName("consequential changes contribute to FileChangeSize")
        void consequentialChanges_Counted() {
            EChange<EObject> originalChange = rootChange("file://original.ecore");
            EChange<EObject> consequentialChange = rootChange("file://consequential.ecore");
            PropagatedChange pc = propagatedChange(
                vitruviusChange(List.of(originalChange)),
                vitruviusChange(List.of(consequentialChange)));
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(2, result.fileChangeSize());
        }

        @Test
        @DisplayName("file with names of changed files is created")
        void changedFiles_created() {
            EChange<EObject> change = rootChange("file://model.ecore");
            propagatedChange(vitruviusChange(List.of(change)), null);
            File f = new File("changed-files-report.txt");
            assertTrue(f.exists());
        }
    }


    // -------------Element Change Operation Count-------------

    @Nested
    @DisplayName("calculateElementChangeSize")
    class ElementChangeOperationCountTests {

        @Test
        @DisplayName("empty propagated changes yield ElementChangeSize of 0")
        void emptyChanges_yieldsZero() {
            BasicMetricsResult result = propagate(List.of());
            assertEquals(0, result.elementChangeOperationCount());
        }

        @Test
        @DisplayName("one original change and no consequential change yield ElementChangeSize of 1")
        void oneOriginalNoConsequential_yieldsOne() {
            EChange<EObject> change = rootChange("file://model.ecore");
            PropagatedChange pc = propagatedChange(vitruviusChange(List.of(change)), null);
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(1, result.elementChangeOperationCount());
        }

        @Test
        @DisplayName("distinct original and consequential change instances yield elementChangeSize of 2")
        void distinctOriginalAndConsequential_yieldTwo() {
            EChange<EObject> originalChange = rootChange("file://a.ecore");
            EChange<EObject> consequentialChange = rootChange("file://b.ecore");
            PropagatedChange pc = propagatedChange(
                vitruviusChange(List.of(originalChange)),
                vitruviusChange(List.of(consequentialChange)));
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(2, result.elementChangeOperationCount());
        }

        @Test
        @DisplayName("same EChange instance appearing in both original and consequential is counted once")
        void sameInstance_inOriginalAndConsequential_countedOnce() {
            EChange<EObject> sharedChange = rootChange("file://model.ecore");
            PropagatedChange pc = propagatedChange(
                vitruviusChange(List.of(sharedChange)),
                vitruviusChange(List.of(sharedChange)));
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(1, result.elementChangeOperationCount());
        }

        @Test
        @DisplayName("null original is skipped; consequential changes are still counted")
        void nullOriginal_consequentialStillCounted() {
            EChange<EObject> consequentialChange = rootChange("file://b.ecore");
            PropagatedChange pc = propagatedChange(
                null,
                vitruviusChange(List.of(consequentialChange)));
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(1, result.elementChangeOperationCount());
        }

        @Test
        @DisplayName("null consequential is skipped; original changes are still counted")
        void nullConsequential_originalStillCounted() {
            EChange<EObject> originalChange = rootChange("file://a.ecore");
            PropagatedChange pc = propagatedChange(
                vitruviusChange(List.of(originalChange)),
                null);
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(1, result.elementChangeOperationCount());
        }

        @Test
        @DisplayName("distinct EChange instances across multiple PropagatedChanges are all counted")
        void multipleChanges_distinctInstances_allCounted() {
            EChange<EObject> c1 = rootChange("file://a.ecore");
            EChange<EObject> c2 = rootChange("file://b.ecore");
            EChange<EObject> c3 = rootChange("file://c.ecore");
            PropagatedChange pc1 = propagatedChange(
                vitruviusChange(List.of(c1)),
                vitruviusChange(List.of(c2)));
            PropagatedChange pc2 = propagatedChange(
                vitruviusChange(List.of(c3)),
                null);
            BasicMetricsResult result = propagate(List.of(pc1, pc2));
            assertEquals(3, result.elementChangeOperationCount());
        }

        @Test
        @DisplayName("both null original and null consequential contribute 0 to ElementChangeSize")
        void bothNull_contributesZero() {
            PropagatedChange pc = propagatedChange(null, null);
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(0, result.elementChangeOperationCount());
        }
    }


    // -------------Element Change Size-------------

    @Nested
    @DisplayName("computeElementChangeSize")
    class ElementChangeSizeTests {

        /** Reflects into Uuid's package-private constructor so tests can create Uuid instances. */
        private Uuid uuid(String raw) {
            try {
                Constructor<Uuid> ctor = Uuid.class.getDeclaredConstructor(String.class);
                ctor.setAccessible(true);
                return ctor.newInstance(raw);
            } catch (Exception e) {
                throw new RuntimeException("Cannot create Uuid via reflection", e);
            }
        }

        private void withUuid(UuidResolver uuidResolver, EObject element, String rawValue) {
            when(uuidResolver.hasUuid(element)).thenReturn(true);
            when(uuidResolver.getUuid(element)).thenReturn(uuid(rawValue));
        }

        @SuppressWarnings("unchecked")
        private CreateEObject<EObject> createChangeFor(EObject element) {
            CreateEObject<EObject> change = mock(CreateEObject.class);
            when(change.getAffectedElement()).thenReturn(element);
            return change;
        }

        private BasicMetricsCalculation calculationWithResolver(UuidResolver uuidResolver) {
            ViewSource viewSource = mock(ViewSource.class);
            when(viewSource.getViewSourceModels()).thenReturn(List.of());
            return new BasicMetricsCalculation(viewSource, new EChangeToEntryConverter(uuidResolver),
                new SemanticChangeBuffer());
        }

        @Test
        @DisplayName("empty propagated changes yield ElementChangeSize of 0")
        void emptyChanges_yieldsZero() {
            BasicMetricsResult result = propagate(List.of());
            assertEquals(0, result.elementChangeSize());
        }

        @Test
        @DisplayName("single change yields ElementChangeSize of 1")
        void singleChange_yieldsOne() {
            EChange<EObject> change = rootChange("file://model.ecore");
            PropagatedChange pc = propagatedChange(vitruviusChange(List.of(change)), null);
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(1, result.elementChangeSize());
        }

        @Test
        @DisplayName("both null original and null consequential contribute 0 to ElementChangeSize")
        void bothNull_contributesZero() {
            PropagatedChange pc = propagatedChange(null, null);
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(0, result.elementChangeSize());
        }

        @Test
        @DisplayName("distinct EChange instances that resolve to no element UUID collapse to "
            + "ElementChangeSize of 1, unlike ElementChangeOperationCount which counts instances")
        void distinctUnresolvableInstances_collapseToOneElement() {
            EChange<EObject> c1 = rootChange("file://a.ecore");
            EChange<EObject> c2 = rootChange("file://b.ecore");
            PropagatedChange pc = propagatedChange(vitruviusChange(List.of(c1, c2)), null);
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(2, result.elementChangeOperationCount());
            assertEquals(1, result.elementChangeSize());
        }

        @Test
        @DisplayName("changes on two different elements yield ElementChangeSize of 2")
        void twoChangesOnDifferentElements_yieldsTwo() {
            UuidResolver uuidResolver = mock(UuidResolver.class);
            BasicMetricsCalculation calculation = calculationWithResolver(uuidResolver);
            EObject elementX = mock(EObject.class);
            EObject elementY = mock(EObject.class);
            withUuid(uuidResolver, elementX, "uuid-x");
            withUuid(uuidResolver, elementY, "uuid-y");
            PropagatedChange pc = propagatedChange(
                vitruviusChange(List.of(createChangeFor(elementX), createChangeFor(elementY))), null);

            calculation.onChangePropagationStart();
            BasicMetricsResult result = calculation.computeMetrics(List.of(pc));

            assertEquals(2, result.elementChangeOperationCount());
            assertEquals(2, result.elementChangeSize());
        }

        @Test
        @DisplayName("two distinct EChange instances on the same element yield ElementChangeSize of 1")
        void twoChangesOnSameElement_distinctInstances_yieldsOne() {
            UuidResolver uuidResolver = mock(UuidResolver.class);
            BasicMetricsCalculation calculation = calculationWithResolver(uuidResolver);
            EObject sharedElement = mock(EObject.class);
            withUuid(uuidResolver, sharedElement, "uuid-shared");
            PropagatedChange pc = propagatedChange(
                vitruviusChange(List.of(createChangeFor(sharedElement))),
                vitruviusChange(List.of(createChangeFor(sharedElement))));

            calculation.onChangePropagationStart();
            BasicMetricsResult result = calculation.computeMetrics(List.of(pc));

            assertEquals(2, result.elementChangeOperationCount());
            assertEquals(1, result.elementChangeSize());
        }

        @Test
        @DisplayName("the same element changed across multiple PropagatedChanges is deduplicated")
        void sameElement_acrossMultiplePropagatedChanges_deduplicated() {
            UuidResolver uuidResolver = mock(UuidResolver.class);
            BasicMetricsCalculation calculation = calculationWithResolver(uuidResolver);
            EObject sharedElement = mock(EObject.class);
            withUuid(uuidResolver, sharedElement, "uuid-shared");
            PropagatedChange pc1 = propagatedChange(
                vitruviusChange(List.of(createChangeFor(sharedElement))), null);
            PropagatedChange pc2 = propagatedChange(
                vitruviusChange(List.of(createChangeFor(sharedElement))), null);

            calculation.onChangePropagationStart();
            BasicMetricsResult result = calculation.computeMetrics(List.of(pc1, pc2));

            assertEquals(1, result.elementChangeSize());
        }
    }


    // -------------Model Change Size-------------

    @Nested
    @DisplayName("computeModelChangeSize")
    class ModelChangeSizeTests {

        private List<Resource> resourceList(int n) {
            List<Resource> list = new ArrayList<>();
            for (int i = 0; i < n; i++) list.add(mock(Resource.class));
            return list;
        }

        private BasicMetricsResult propagateWithModelCounts(int sizeBefore, int sizeAfter) {
            ViewSource vs = mock(ViewSource.class);
            when(vs.getViewSourceModels())
                .thenReturn(resourceList(sizeBefore))
                .thenReturn(resourceList(sizeAfter));
            UuidResolver uuidResolver = mock(UuidResolver.class);
            BasicMetricsCalculation calculation = new BasicMetricsCalculation(vs, new EChangeToEntryConverter(uuidResolver),
                new SemanticChangeBuffer());
            calculation.onChangePropagationStart();
            return calculation.computeMetrics(List.of());
        }

        @Test
        @DisplayName("same model count before and after yields ModelChangeSize of 0")
        void noChange_yieldsZero() {
            PropagatedChange pc = propagatedChange(vitruviusChange(List.of()), null);
            BasicMetricsResult result = propagate(List.of(pc));
            assertEquals(0, result.modelSizeBefore());
            assertEquals(0, result.modelSizeAfter());
        }

        @Test
        @DisplayName("two models added yields ModelChangeSize of 2")
        void twoModelsAdded_yieldsTwo() {
            BasicMetricsResult result = propagateWithModelCounts(0, 2);
            assertEquals(0, result.modelSizeBefore());
            assertEquals(2, result.modelSizeAfter());
            assertEquals(2, result.modelSizeAfter() - result.modelSizeBefore());
        }

        @Test
        @DisplayName("one model removed yields ModelChangeSize of -1")
        void oneModelRemoved_yieldsMinusOne() {
            BasicMetricsResult result = propagateWithModelCounts(2, 1);
            assertEquals(2, result.modelSizeBefore());
            assertEquals(1, result.modelSizeAfter());
            assertEquals(-1, result.modelSizeAfter() - result.modelSizeBefore());
        }

        @Test
        @DisplayName("computeMetrics without a preceding onChangePropagationStart falls back to "
            + "modelSizeBefore=modelSizeAfter, yielding ModelChangeSize of 0")
        void noPrecedingStart_fallsBackToZeroDelta() {
            ViewSource vs = mock(ViewSource.class);
            when(vs.getViewSourceModels()).thenReturn(resourceList(3));
            UuidResolver uuidResolver = mock(UuidResolver.class);
            BasicMetricsCalculation calculation = new BasicMetricsCalculation(vs,
                new EChangeToEntryConverter(uuidResolver), new SemanticChangeBuffer());

            BasicMetricsResult result = calculation.computeMetrics(List.of());

            assertEquals(3, result.modelSizeAfter());
            assertEquals(3, result.modelSizeBefore());
        }
    }


    // -------------Change Type Count-------------

    @Nested
    @DisplayName("computeChangeTypeCount")
    class ChangeTypeCountTests {

        @Test
        @DisplayName("empty propagated changes yield empty change type count map")
        void emptyChanges_yieldsEmptyMap() {
            BasicMetricsResult result = propagate(List.of());
            assertTrue(result.changeTypeCounts().isEmpty());
        }

        @Test
        @DisplayName("null original is skipped, yielding empty change type count map")
        void nullOriginal_yieldsEmptyMap() {
            PropagatedChange pc = propagatedChange(null, null);
            BasicMetricsResult result = propagate(List.of(pc));
            assertTrue(result.changeTypeCounts().isEmpty());
        }

        @Test
        @DisplayName("one original change yields exactly one entry with count 1")
        void oneOriginalChange_oneEntry_countOne() {
            EChange<EObject> change = rootChange("file://model.ecore");
            PropagatedChange pc = propagatedChange(vitruviusChange(List.of(change)), null);
            BasicMetricsResult result = propagate(List.of(pc));
            Map<SemanticChangeType, Integer> counts = result.changeTypeCounts();
            assertEquals(1, counts.size());
            assertEquals(1, counts.values().iterator().next());
        }

        @Test
        @DisplayName("two original changes of the same type yield one entry with count 2")
        void twoOriginalChanges_sameType_countTwo() {
            EChange<EObject> c1 = rootChange("file://a.ecore");
            EChange<EObject> c2 = rootChange("file://b.ecore");
            PropagatedChange pc = propagatedChange(vitruviusChange(List.of(c1, c2)), null);
            BasicMetricsResult result = propagate(List.of(pc));
            Map<SemanticChangeType, Integer> counts = result.changeTypeCounts();
            assertEquals(1, counts.size());
            assertEquals(2, counts.values().iterator().next());
        }

        @Test
        @SuppressWarnings("unchecked")
        @DisplayName("two original changes of different types yield two separate entries")
        void twoOriginalChanges_differentTypes_twoEntries() {
            EChange<EObject> unrecognizedChange = rootChange("file://model.ecore");
            EChange<EObject> createChange = mock(CreateEObject.class);
            PropagatedChange pc = propagatedChange(
                vitruviusChange(List.of(unrecognizedChange, createChange)), null);
            BasicMetricsResult result = propagate(List.of(pc));
            Map<SemanticChangeType, Integer> counts = result.changeTypeCounts();
            assertEquals(2, counts.size());
            counts.values().forEach(count -> assertEquals(1, count));
        }

        @Test
        @DisplayName("original changes across multiple PropagatedChanges are aggregated")
        void acrossPropagatedChanges_countsAggregated() {
            EChange<EObject> c1 = rootChange("file://a.ecore");
            EChange<EObject> c2 = rootChange("file://b.ecore");
            PropagatedChange pc1 = propagatedChange(vitruviusChange(List.of(c1)), null);
            PropagatedChange pc2 = propagatedChange(vitruviusChange(List.of(c2)), null);
            BasicMetricsResult result = propagate(List.of(pc1, pc2));
            Map<SemanticChangeType, Integer> counts = result.changeTypeCounts();
            assertEquals(2, counts.values().stream().mapToInt(i -> i).sum());
        }
    }


    // -------------Propagation Time-------------

    @Nested
    @DisplayName("computePropagationTime")
    class PropagationTimeTests {

        @Test
        @DisplayName("when onChangePropagationStart is not called, all time components are 0")
        void noStartedCall_allTimeComponentsAreZero() {
            buffer.computeMetrics(List.of());
            BasicMetricsResult result = buffer.drain().get(0);
            assertEquals(0, result.propagationMinutes());
            assertEquals(0, result.propagationSeconds());
            assertEquals(0, result.propagationMilliseconds());
        }

        @Test
        @DisplayName("after start and finish, all time components are non-negative and within range")
        void normalCall_timeComponentsInRange() {
            BasicMetricsResult result = propagate(List.of());
            assertTrue(result.propagationMinutes() >= 0);
            assertTrue(result.propagationSeconds() >= 0 && result.propagationSeconds() < 60);
            assertTrue(result.propagationMilliseconds() >= 0 && result.propagationMilliseconds() < 1000);
        }

        @Test
        @DisplayName("elapsed time is captured between start and finish after a deliberate delay")
        void withDelay_timeIsPositive() throws InterruptedException {
            buffer.onChangePropagationStart();
            Thread.sleep(50);
            buffer.computeMetrics(List.of());
            BasicMetricsResult result = buffer.drain().get(0);
            long totalMs = result.propagationMinutes() * 60000
                    + result.propagationSeconds() * 1000
                    + result.propagationMilliseconds();
            assertTrue(totalMs >= 40);
        }

        @Test
        @DisplayName("a second propagation captures fresh timing")
        void secondPropagation_capturesFreshTime() {
            propagate(List.of());

            BasicMetricsResult result = propagate(List.of());
            assertTrue(result.propagationMinutes() >= 0);
            assertTrue(result.propagationSeconds() >= 0 && result.propagationSeconds() < 60);
            assertTrue(result.propagationMilliseconds() >= 0 && result.propagationMilliseconds() < 1000);
        }
    }
}
