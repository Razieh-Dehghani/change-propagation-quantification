package tools.vitruv.framework.vsum.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import tools.vitruv.change.composite.description.PropagatedChange;
import tools.vitruv.framework.vsum.metrics.calculation.ConsistencyConstraintChecker;
import tools.vitruv.framework.vsum.metrics.calculation.ConsistencyOutcomeMetricsCalculation;
import tools.vitruv.framework.vsum.metrics.calculation.ConstraintCheckSummary;
import tools.vitruv.framework.vsum.metrics.data.ConsistencyOutcomeMetricsResult;
import tools.vitruv.framework.vsum.metrics.storage.ConsistencyOutcomeMetricsBuffer;

/**
 * Unit tests for the metric calculations in {@link ConsistencyOutcomeMetricsCalculation}, exercised through
 * {@link ConsistencyOutcomeMetricsBuffer}.
 *
 * <p>Methods are tested through the public API:
 * {@link ConsistencyOutcomeMetricsCalculation#computeMetrics} returns a 
 * {@link ConsistencyOutcomeMetricsResult} which is then asserted on directly.
 */
public class ConsistencyOutcomeMetricsTests {

    private ConsistencyConstraintChecker checker;
    private ConsistencyOutcomeMetricsBuffer buffer;

    @BeforeEach
    void setUp() {
        checker = mock(ConsistencyConstraintChecker.class);
        buffer = new ConsistencyOutcomeMetricsBuffer(checker);
    }

    // ---- Helpers ----

    private ConsistencyOutcomeMetricsResult compute() {
        // the calculation re-evaluates the whole model via the checker rather than reading
        // the propagated changes, so their content is irrelevant here.
        buffer.computeMetrics(List.<PropagatedChange>of());
        List<ConsistencyOutcomeMetricsResult> results = buffer.drain();
        return results.get(results.size() - 1);
    }

    private void stubSummary(int totalEvaluated, int violated) {
        when(checker.checkConstraints())
            .thenReturn(new ConstraintCheckSummary(totalEvaluated, violated));
    }

    // ----- Consistency Violation Count ----

    @Nested
    @DisplayName("calculateConsistencyViolationCount")
    class consistencyViolationCountTests {

        @Test
        @DisplayName("no violated constraints yields CVC of 0")
        void noViolations_yieldsZero() {
            stubSummary(10, 0);
            ConsistencyOutcomeMetricsResult result = compute();
            assertEquals(0, result.consistencyViolationCount());
        }

        @Test
        @DisplayName("CVC equals the violated count reported by the checker")
        void violations_areReportedDirectly() {
            stubSummary(10, 3);
            ConsistencyOutcomeMetricsResult result = compute();
            assertEquals(3, result.consistencyViolationCount());
        }

        @Test
        @DisplayName("all constraints violated yields CVC equal to the total")
        void allViolated_yieldsTotal() {
            stubSummary(4, 4);
            ConsistencyOutcomeMetricsResult result = compute();
            assertEquals(4, result.consistencyViolationCount());
        }

        @Test
        @DisplayName("no evaluated constraints yields CVC of 0")
        void noEvaluatedConstraints_yieldsZero() {
            stubSummary(0, 0);
            ConsistencyOutcomeMetricsResult result = compute();
            assertEquals(0, result.consistencyViolationCount());
        }

        @Test
        @DisplayName("the checker is queried exactly once per computeMetrics call")
        void checker_queriedOncePerCall() {
            stubSummary(5, 1);
            compute();
            verify(checker).checkConstraints();
        }

        @Test
        @DisplayName("counts do not leak state between successive computeMetrics calls")
        void successiveCalls_doNotAccumulate() {
            when(checker.checkConstraints())
                .thenReturn(new ConstraintCheckSummary(10, 4))
                .thenReturn(new ConstraintCheckSummary(10, 0));

            ConsistencyOutcomeMetricsResult first = compute();
            assertEquals(4, first.consistencyViolationCount());

            ConsistencyOutcomeMetricsResult second = compute();
            assertEquals(0, second.consistencyViolationCount());
        }
    }

    // ----- Consistency Preservation Scope ----

    @Nested
    @DisplayName("calculateConsistencyPreservationScope")
    class consistencyPreservationScopeTests {

        @Test
        @DisplayName("no violated constraints yields CPS of 1.0")
        void noViolations_yieldsOne() {
            stubSummary(8, 0);
            ConsistencyOutcomeMetricsResult result = compute();
            assertEquals(1.0f, result.consistencyPreservationScope());
        }

        @Test
        @DisplayName("all constraints violated yields CPS of 0.0")
        void allViolated_yieldsZero() {
            stubSummary(6, 6);
            ConsistencyOutcomeMetricsResult result = compute();
            assertEquals(0.0f, result.consistencyPreservationScope());
        }

        @Test
        @DisplayName("a partial violation yields the corresponding fraction")
        void partialViolation_yieldsFraction() {
            stubSummary(10, 3);
            ConsistencyOutcomeMetricsResult result = compute();
            assertEquals(0.7f, result.consistencyPreservationScope());
        }

        @Test
        @DisplayName("no evaluated constraints yields CPS of 1.0 rather than dividing by zero")
        void noEvaluatedConstraints_yieldsOne() {
            stubSummary(0, 0);
            ConsistencyOutcomeMetricsResult result = compute();
            assertEquals(1.0f, result.consistencyPreservationScope());
        }

        @Test
        @DisplayName("CPS is recomputed independently on each computeMetrics call")
        void successiveCalls_doNotAccumulate() {
            when(checker.checkConstraints())
                .thenReturn(new ConstraintCheckSummary(4, 4))
                .thenReturn(new ConstraintCheckSummary(4, 0));

            ConsistencyOutcomeMetricsResult first = compute();
            assertEquals(0.0f, first.consistencyPreservationScope());

            ConsistencyOutcomeMetricsResult second = compute();
            assertEquals(1.0f, second.consistencyPreservationScope());
        }
    }
}
