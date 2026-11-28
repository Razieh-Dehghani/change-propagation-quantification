package tools.vitruv.framework.vsum.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import tools.vitruv.framework.vsum.branch.data.ConflictSeverity;
import tools.vitruv.framework.vsum.branch.data.ReplayResult;
import tools.vitruv.framework.vsum.branch.data.SemanticConflict;
import tools.vitruv.framework.vsum.branch.storage.SemanticChangeEntry;
import tools.vitruv.framework.vsum.branch.storage.SemanticChangeType;
import tools.vitruv.framework.vsum.metrics.calculation.MergeConflictMetricsCalculation;
import tools.vitruv.framework.vsum.metrics.data.MergeConflictMetricsResult;


/**
 * Unit tests for the metric calculations in {@link MergeConflictMetricsCalculation}.
 *
 * <p>Tests are driven through the public API: {@link MergeConflictMetricsCalculation#computeMetrics}
 * returns a {@link MergeConflictMetricsResult}, both asserted on directly.
 */
public class MergeConflictMetricsTest {

    private MergeConflictMetricsCalculation conflictCalc;

    @BeforeEach
    void setUp() {
        conflictCalc = new MergeConflictMetricsCalculation();
    }


    // ---- helpers ----

    private static SemanticChangeEntry entry(String uuid, String feature) {
        return SemanticChangeEntry.builder()
            .changeType(SemanticChangeType.ATTRIBUTE_CHANGED)
            .emfType("ReplaceSingleValuedEAttribute")
            .elementUuid(uuid)
            .feature(feature)
            .build();
    }

    private static SemanticConflict conflict(String uuid, String feature) {
        SemanticChangeEntry side = entry(uuid, feature);
        return new SemanticConflict(uuid, feature, side, side, ConflictSeverity.HIGH);
    }

    private static ReplayResult replayResult(List<SemanticChangeEntry> changesOnA,
                                             List<SemanticChangeEntry> changesOnB,
                                             List<SemanticConflict> conflicts) {
        return new ReplayResult(null, List.of(), List.of(), changesOnA, changesOnB, conflicts);
    }

    private static ReplayResult emptyReplay() {
        return replayResult(List.of(), List.of(), List.of());
    }

    private MergeConflictMetricsResult computePropagationMetrics(ReplayResult rr) {
        return conflictCalc.computeMetrics(rr);
    }


    // ---- Scenarios ----

    /**
     * Named {@link SemanticChangeEntry} constants.
     * Add new entries here; tests reference them by name.
     */
    static final class Changes {
        static final SemanticChangeEntry E1_NAME  = entry("e1", "name");
        static final SemanticChangeEntry E2_NAME  = entry("e2", "name");
        static final SemanticChangeEntry E3_NAME  = entry("e3", "name");
        static final SemanticChangeEntry E4_NAME  = entry("e4", "name");
        static final SemanticChangeEntry E2_VALUE = entry("e2", "value");

        private Changes() {}
    }

    /**
     * Named {@link SemanticConflict} constants.
     * Add new conflicts here; tests reference them by name.
     */
    static final class Conflicts {
        static final SemanticConflict E1_NAME  = conflict("e1", "name");
        static final SemanticConflict E2_VALUE = conflict("e2", "value");

        private Conflicts() {}
    }

    /**
     * Named {@link ReplayResult} scenarios.
     * Each constant is named for what it models, not for a specific metric.
     * Add new scenarios here to make them available to all test classes.
     */
    static final class Replays {
        /** No changes on either branch. */
        static final ReplayResult EMPTY =
            emptyReplay();

        /** Only branch A carries changes — classic fast-forward. */
        static final ReplayResult FAST_FORWARD_A =
            replayResult(List.of(Changes.E1_NAME), List.of(), List.of());

        /** A:{e1}, B:{e2} — one distinct change each, no overlap, no conflicts. */
        static final ReplayResult NON_OVERLAPPING =
            replayResult(List.of(Changes.E1_NAME), List.of(Changes.E2_NAME), List.of());

        /** A:{e1}, B:{e1} — both touch the same element but no conflict is detected. */
        static final ReplayResult OVERLAPPING_NO_CONFLICT =
            replayResult(List.of(Changes.E1_NAME), List.of(Changes.E1_NAME), List.of());

        /** A:{e1}, B:{e1} — single overlapping change with a conflict — density 1/1 = 1.0. */
        static final ReplayResult ALL_CONFLICTING =
            replayResult(List.of(Changes.E1_NAME), List.of(Changes.E1_NAME), List.of(Conflicts.E1_NAME));

        /** A:{e1}, B:{e2} — 2 changes total, 1 conflict on e1 — density 1/2 = 0.5. */
        static final ReplayResult ONE_CONFLICT_OF_TWO =
            replayResult(List.of(Changes.E1_NAME), List.of(Changes.E2_NAME), List.of(Conflicts.E1_NAME));

        /** A:{e1,e2}, B:{e3,e4} — 4 changes total, 1 conflict on e1 */
        static final ReplayResult ONE_CONFLICT_OF_FOUR =
            replayResult(
                List.of(Changes.E1_NAME, Changes.E2_NAME),
                List.of(Changes.E3_NAME, Changes.E4_NAME),
                List.of(Conflicts.E1_NAME));

        /**
         * A:{e1,e2}, B:{e1,e3} — e1 overlaps with conflict; e2 and e3 are fast-forward only.
         */
        static final ReplayResult TWO_FF_ONE_CONFLICT =
            replayResult(
                List.of(Changes.E1_NAME, Changes.E2_NAME),
                List.of(Changes.E1_NAME, Changes.E3_NAME),
                List.of(Conflicts.E1_NAME));

        /**
         * A:{e1,e2}, B:{e1,e2} — both overlap; e1 conflicts, e2 merged cleanly.
         */
        static final ReplayResult ONE_SUCCESS_ONE_CONFLICT =
            replayResult(
                List.of(Changes.E1_NAME, Changes.E2_NAME),
                List.of(Changes.E1_NAME, Changes.E2_NAME),
                List.of(Conflicts.E1_NAME));

        /** A:{e1/name, e2/value}, B:{e1/name, e2/value} — two fully overlapping conflicts. */
        static final ReplayResult TWO_CONFLICTS =
            replayResult(
                List.of(Changes.E1_NAME, Changes.E2_VALUE),
                List.of(Changes.E1_NAME, Changes.E2_VALUE),
                List.of(Conflicts.E1_NAME, Conflicts.E2_VALUE));

        private Replays() {}
    }


    // ---- Conflict Density ----

    @Nested
    @DisplayName("computeConflictDensity")
    class ConflictDensityTests {

        @Test
        @DisplayName("null replayResult yields conflict density of -1 — also tests NPE fix in mergeSuccessRate")
        void nullReplayResult_yieldsMinusOne() {
            MergeConflictMetricsResult result = computePropagationMetrics(null);
            assertEquals(-1.0f, result.conflictDensity());
        }

        @Test
        @DisplayName("no changes, no conflicts yields conflict density of 0")
        void noChanges_yieldsZero() {
            MergeConflictMetricsResult result = computePropagationMetrics(Replays.EMPTY);
            assertEquals(0.0f, result.conflictDensity());
        }

        @Test
        @DisplayName("1 conflict out of 2 total changes yields conflict density of 0.5")
        void oneConflictTwoChanges_yieldsHalf() {
            MergeConflictMetricsResult result = computePropagationMetrics(Replays.ONE_CONFLICT_OF_TWO);
            assertEquals(0.5f, result.conflictDensity());
        }

        @Test
        @DisplayName("1 conflict out of 4 total changes yields conflict density of 0.25")
        void oneConflictFourChanges_yieldsQuarter() {
            MergeConflictMetricsResult result = computePropagationMetrics(Replays.ONE_CONFLICT_OF_FOUR);
            assertEquals(0.25f, result.conflictDensity());
        }

        @Test
        @DisplayName("all changes conflict yields conflict density of 1.0")
        void allConflict_yieldsOne() {
            MergeConflictMetricsResult result = computePropagationMetrics(Replays.ALL_CONFLICTING);
            assertEquals(1.0f, result.conflictDensity());
        }
    }


    // ---- Merge Operation Success Rate ----

    @Nested
    @DisplayName("computeMergeSuccessRate")
    class MergeOperationSuccessRateTests {

        @Test
        @DisplayName("null replayResult should yield success rate of -1")
        void nullReplayResult_shouldYieldZero_currentlyNPE() {
            MergeConflictMetricsResult result = computePropagationMetrics(null);
            assertEquals(-1.0f, result.mergeOperationSuccessRate());
        }

        @Test
        @DisplayName("no changes on either branch yields success rate of 0")
        void noChanges_yieldsZero() {
            MergeConflictMetricsResult result = computePropagationMetrics(Replays.EMPTY);
            assertEquals(0.0f, result.mergeOperationSuccessRate());
        }

        @Test
        @DisplayName("changes only on A (fast-forward scenario) yield success rate of 1.0")
        void changesOnlyOnA_yieldOne() {
            MergeConflictMetricsResult result = computePropagationMetrics(Replays.FAST_FORWARD_A);
            assertEquals(1.0f, result.mergeOperationSuccessRate());
        }

        @Test
        @DisplayName("non-overlapping changes on both branches yield success rate of 1.0")
        void nonOverlapping_yieldOne() {
            MergeConflictMetricsResult result = computePropagationMetrics(Replays.NON_OVERLAPPING);
            assertEquals(1.0f, result.mergeOperationSuccessRate());
        }

        @Test
        @DisplayName("overlapping change on both branches with no conflict yields success rate of 1.0")
        void overlappingNoConflict_yieldOne() {
            MergeConflictMetricsResult result = computePropagationMetrics(Replays.OVERLAPPING_NO_CONFLICT);
            assertEquals(1.0f, result.mergeOperationSuccessRate());
        }

        @Test
        @DisplayName("2 ff-changes and 1 conflicting change yield success rate of 2/3")
        void twoFfOneConflict_yieldsTwoThirds() {
            // A:{e1,e2}, B:{e1,e3} — onlyOnA={e2}(1), onlyOnB={e3}(1), overlap e1 conflicts
            // mFf=2, mSucc=0, mConflict=1 → total=3, rate=2/3
            MergeConflictMetricsResult result = computePropagationMetrics(Replays.TWO_FF_ONE_CONFLICT);
            assertEquals(2f / 3f, result.mergeOperationSuccessRate());
        }

        @Test
        @DisplayName("one successful overlap and one conflicting overlap yield success rate of 0.5")
        void oneSuccessOneConflict_yieldsHalf() {
            // A:{e1,e2}, B:{e1,e2} — onlyOnA={}, onlyOnB={}, overlap={e1,e2}; e1 conflicts, e2 ok
            // mFf=0, mSucc=1, mConflict=1 → total=2, rate=0.5
            MergeConflictMetricsResult result = computePropagationMetrics(Replays.ONE_SUCCESS_ONE_CONFLICT);
            assertEquals(0.5f, result.mergeOperationSuccessRate());
        }
    }



    // ---- Semantic Conflict Count ----

    @Nested
    @DisplayName("computeSemanticConflictCount")
    class SemanticConflictCountTests {

        @Test
        @DisplayName("null replayResult yields sentinel value of -1 — also tests NPE fix in mergeSuccessRate")
        void nullReplayResult_yieldsMinusOne() {
            MergeConflictMetricsResult result = computePropagationMetrics(null);
            assertEquals(-1, result.semanticConflictCount());
        }

        @Test
        @DisplayName("no conflicts yields count of 0")
        void noConflicts_yieldsZero() {
            MergeConflictMetricsResult result = computePropagationMetrics(Replays.EMPTY);
            assertEquals(0, result.semanticConflictCount());
        }

        @Test
        @DisplayName("two conflicts yields count of 2")
        void twoConflicts_yieldsTwo() {
            MergeConflictMetricsResult result = computePropagationMetrics(Replays.TWO_CONFLICTS);
            assertEquals(2, result.semanticConflictCount());
        }

        @Test
        @DisplayName("conflict count matches getConflicts().size() regardless of change list size")
        void conflictCountIndependentOfChanges() {
            // 4 changes total (A:{e1,e2}, B:{e1,e3}) but only 1 conflict on e1
            MergeConflictMetricsResult result = computePropagationMetrics(Replays.TWO_FF_ONE_CONFLICT);
            assertEquals(1, result.semanticConflictCount());
        }
    }
}
