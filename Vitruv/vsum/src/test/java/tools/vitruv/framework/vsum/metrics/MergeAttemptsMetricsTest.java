package tools.vitruv.framework.vsum.metrics;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import tools.vitruv.framework.vsum.branch.data.ModelMergeResult;
import tools.vitruv.framework.vsum.metrics.calculation.MergeAttemptMetricsCalculation;
import tools.vitruv.framework.vsum.metrics.data.MergeAttemptMetricsResult;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the metric calculations in {@link MergeAttemptMetricsCalculation}.
 *
 * <p>Tests are driven through the public API: {@link MergeAttemptMetricsCalculation#computeMetrics}
 * returns a {@link MergeAttemptMetricsResult}, both asserted on directly.
 *
 * <p>Scenario catalogs ({@link Changes}, {@link Conflicts}, {@link Replays}) hold named
 * constants that can be reused across test classes and extended without touching test bodies.
 */
class MergeAttemptsMetricsTest {

    private MergeAttemptMetricsCalculation attemptCalc;

    @BeforeEach
    void setUp() {
        attemptCalc = new MergeAttemptMetricsCalculation();
    }


    // ---- helpers ----

    private MergeAttemptMetricsResult computeMergeMetrics(ModelMergeResult mr) {
        return attemptCalc.computeMetrics(mr);
    }


    /**
     * Reads a private field of {@link #attemptCalc} via reflection. Used to observe the internal
     * observation window / sample lists that {@code computeMergeFrequency} and
     * {@code computeMergeFrequencySuccessCorrelation} maintain but do not otherwise expose.
     */
    private Object getField(String fieldName) throws Exception {
        Field field = MergeAttemptMetricsCalculation.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.get(attemptCalc);
    }


    /** Invokes the private {@code pearsonCorrelation} method directly to test its math in isolation. */
    private float pearsonCorrelation(List<Double> xs, List<Double> ys) throws Exception {
        Method method = MergeAttemptMetricsCalculation.class.getDeclaredMethod("pearsonCorrelation", List.class, List.class);
        method.setAccessible(true);
        return (float) method.invoke(attemptCalc, xs, ys);
    }


    // ---- Branches Merge Success Rate ----

    @Nested
    @DisplayName("computeBranchesMergeSuccessRate")
    class BranchesMergeSuccessRateTests {

        @Test
        @DisplayName("null mergeResult contributes nothing; initial rate is 0")
        void nullMergeResult_yieldsZero() {
            MergeAttemptMetricsResult result = computeMergeMetrics(null);
            assertEquals(0.0f, result.branchesMergeSuccessRate());
        }

        @Test
        @DisplayName("single SUCCESS yields rate of 1.0")
        void singleSuccess_yieldsOne() {
            MergeAttemptMetricsResult result = computeMergeMetrics(
                ModelMergeResult.success("main", "feature", "abc1234"));
            assertEquals(1.0f, result.branchesMergeSuccessRate());
        }

        @Test
        @DisplayName("single FAST_FORWARD yields rate of 1.0")
        void singleFastForward_yieldsOne() {
            MergeAttemptMetricsResult result = computeMergeMetrics(
                ModelMergeResult.fastForward("main", "feature", "abc1234"));
            assertEquals(1.0f, result.branchesMergeSuccessRate());
        }

        @Test
        @DisplayName("single CONFLICTING yields rate of 0.0")
        void singleConflicting_yieldsZero() {
            MergeAttemptMetricsResult result = computeMergeMetrics(
                ModelMergeResult.conflicting("main", "feature", List.of("model.ecore")));
            assertEquals(0.0f, result.branchesMergeSuccessRate());
        }

        @Test
        @DisplayName("single FAILED yields rate of 0.0")
        void singleFailed_yieldsZero() {
            MergeAttemptMetricsResult result = computeMergeMetrics(
                ModelMergeResult.failed("main", "feature", "build error"));
            assertEquals(0.0f, result.branchesMergeSuccessRate());
        }

        @Test
        @DisplayName("one SUCCESS and one CONFLICTING yield rate of 0.5")
        void successAndConflict_yieldsHalf() {
            computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc"));
            MergeAttemptMetricsResult result = computeMergeMetrics(
                ModelMergeResult.conflicting("main", "feature", List.of()));
            assertEquals(0.5f, result.branchesMergeSuccessRate());
        }

        @Test
        @DisplayName("counters accumulate: 3 successes out of 4 calls yields 0.75")
        void accumulates_threeOutOfFour() {
            computeMergeMetrics(ModelMergeResult.success("m", "f", "1"));
            computeMergeMetrics(ModelMergeResult.success("m", "f", "2"));
            computeMergeMetrics(ModelMergeResult.success("m", "f", "3"));
            MergeAttemptMetricsResult result = computeMergeMetrics(
                ModelMergeResult.failed("m", "f", "err"));
            assertEquals(0.75f, result.branchesMergeSuccessRate());
        }

        @Test
        @DisplayName("FAST_FORWARD counts as success: one FF and one FAILED yield 0.5")
        void fastForwardCountsAsSuccess() {
            computeMergeMetrics(ModelMergeResult.fastForward("m", "f", "ff1"));
            MergeAttemptMetricsResult result = computeMergeMetrics(
                ModelMergeResult.failed("m", "f", "err"));
            assertEquals(0.5f, result.branchesMergeSuccessRate());
        }
    }


    // ---- Merge Frequency ----

    @Nested
    @DisplayName("computeMergeFrequency")
    class MergeFrequencyTests {

        @Test
        @DisplayName("no merge attempts yields frequency of 0")
        void noMergeAttempts_yieldsZero() {
            MergeAttemptMetricsResult result = computeMergeMetrics(null);
            assertEquals(0.0f, result.mergeFrequency());
        }

        @Test
        @DisplayName("null mergeResult still anchors the observation window to today")
        void nullMergeResult_stillInitializesWindowToToday() throws Exception {
            computeMergeMetrics(null);
            assertEquals(LocalDate.now(), getField("windowDay"));
        }

        @Test
        @DisplayName("first merge attempt anchors the observation window to today")
        void firstMergeAttempt_initializesWindow() throws Exception {
            computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc1"));
            assertEquals(LocalDate.now(), getField("windowDay"));
        }

        @Test
        @DisplayName("observation window is not reinitialized by subsequent merge attempts on the same day")
        void subsequentAttempts_doNotReinitializeWindow() throws Exception {
            computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc1"));
            Object firstWindowDay = getField("windowDay");

            computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc2"));

            assertEquals(firstWindowDay, getField("windowDay"));
        }

        @Test
        @DisplayName("a clock reading before today's window start yields a frequency of 0")
        void clockBeforeWindowStart_yieldsZero() throws Exception {
            LocalDate today = LocalDate.now();
            LocalDateTime beforeMidnight = today.atStartOfDay().minusSeconds(5);

            try (MockedStatic<LocalDateTime> localDateTimeMock =
                    Mockito.mockStatic(LocalDateTime.class, Mockito.CALLS_REAL_METHODS)) {
                localDateTimeMock.when(LocalDateTime::now).thenReturn(beforeMidnight);

                MergeAttemptMetricsResult result =
                    computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc1"));

                assertEquals(0.0f, result.mergeFrequency());
            }
        }

        @Test
        @DisplayName("frequency is total merge attempts divided by elapsed hours since midnight")
        void frequency_isAttemptsDividedByElapsedHours() throws Exception {
            LocalDate today = LocalDate.now();
            LocalDateTime thirtyMinutesAfterMidnight = today.atStartOfDay().plusMinutes(30);

            try (MockedStatic<LocalDateTime> localDateTimeMock =
                    Mockito.mockStatic(LocalDateTime.class, Mockito.CALLS_REAL_METHODS)) {
                localDateTimeMock.when(LocalDateTime::now).thenReturn(thirtyMinutesAfterMidnight);

                // 1 attempt over 30 elapsed minutes (0.5h) since midnight -> 2.0 attempts/h
                MergeAttemptMetricsResult result =
                    computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc1"));

                assertEquals(2.0f, result.mergeFrequency(), 0.001f);
            }
        }

        @Test
        @DisplayName("frequency scales with the number of accumulated merge attempts")
        void frequency_scalesWithAttemptCount() throws Exception {
            LocalDate today = LocalDate.now();
            LocalDateTime thirtyMinutesAfterMidnight = today.atStartOfDay().plusMinutes(30);

            try (MockedStatic<LocalDateTime> localDateTimeMock =
                    Mockito.mockStatic(LocalDateTime.class, Mockito.CALLS_REAL_METHODS)) {
                localDateTimeMock.when(LocalDateTime::now).thenReturn(thirtyMinutesAfterMidnight);

                computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc1"));
                computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc2"));
                // 3 attempts over 30 elapsed minutes (0.5h) -> 6.0 attempts/h
                MergeAttemptMetricsResult result =
                    computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc3"));

                assertEquals(6.0f, result.mergeFrequency(), 0.002f);
            }
        }
    }


    // ---- Merge Frequency-Success Correlation ----

    @Nested
    @DisplayName("computeMergeFrequencySuccessCorrelation")
    class MergeFrequencySuccessCorrelationTests {

        // ---- pearsonCorrelation ----

        @Test
        @DisplayName("perfectly linearly increasing samples yield a correlation of 1.0")
        void perfectPositiveCorrelation_yieldsOne() throws Exception {
            float correlation = pearsonCorrelation(List.of(1.0, 2.0, 3.0), List.of(2.0, 4.0, 6.0));
            assertEquals(1.0f, correlation, 0.00001f);
        }

        @Test
        @DisplayName("perfectly linearly decreasing samples yield a correlation of -1.0")
        void perfectNegativeCorrelation_yieldsMinusOne() throws Exception {
            float correlation = pearsonCorrelation(List.of(1.0, 2.0, 3.0), List.of(6.0, 4.0, 2.0));
            assertEquals(-1.0f, correlation, 0.00001f);
        }

        @Test
        @DisplayName("zero variance in one sample series yields a correlation of 0 (undefined)")
        void zeroVarianceInY_yieldsZero() throws Exception {
            float correlation = pearsonCorrelation(List.of(1.0, 2.0, 3.0), List.of(5.0, 5.0, 5.0));
            assertEquals(0.0f, correlation);
        }

        @Test
        @DisplayName("fewer than 2 samples yields a correlation of 0")
        void fewerThanTwoSamples_yieldsZero() throws Exception {
            assertEquals(0.0f, pearsonCorrelation(List.of(), List.of()));
            assertEquals(0.0f, pearsonCorrelation(List.of(1.0), List.of(1.0)));
        }

        @Test
        @DisplayName("partially correlated samples yield the expected Pearson coefficient")
        void mixedSamples_yieldsExpectedCoefficient() throws Exception {
            // mean x = mean y = 2.5; covariance sum = 3.0; varX = varY = 5.0 -> 3.0 / sqrt(5*5) = 0.6
            float correlation =
                pearsonCorrelation(List.of(1.0, 2.0, 3.0, 4.0), List.of(2.0, 1.0, 4.0, 3.0));
            assertEquals(0.6f, correlation, 0.00001f);
        }

        // ---- integration ----

        @Test
        @DisplayName("no merge attempts yields a correlation of 0")
        void noMergeAttempts_yieldsZero() {
            MergeAttemptMetricsResult result = computeMergeMetrics(null);
            assertEquals(0.0f, result.mergeFrequencySuccessCorrelation());
        }

        @Test
        @DisplayName("a single merge attempt yields a correlation of 0 (fewer than 2 samples)")
        void singleMergeAttempt_yieldsZero() {
            MergeAttemptMetricsResult result =
                computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc1"));
            assertEquals(0.0f, result.mergeFrequencySuccessCorrelation());
        }

        @Test
        @DisplayName("null mergeResult does not add a correlation sample")
        void nullMergeResult_doesNotAddSample() throws Exception {
            computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc1"));

            computeMergeMetrics(null);

            assertEquals(1, ((List<?>) getField("mfSamples")).size());
            assertEquals(1, ((List<?>) getField("bmsrSamples")).size());
        }

        @Test
        @DisplayName("each non-null merge attempt adds one correlation sample")
        void nonNullMergeResult_addsSample() throws Exception {
            computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc1"));
            computeMergeMetrics(null);
            computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc2"));

            assertEquals(2, ((List<?>) getField("mfSamples")).size());
            assertEquals(2, ((List<?>) getField("bmsrSamples")).size());
        }

        @Test
        @DisplayName("only successful merges yield a constant success rate, so correlation is 0")
        void constantBranchesMergeSuccessRate_yieldsZero() {
            // Branches Merge Success Rate is 1.0 for every sample,
            // -> variance is 0 and correlation is 0
            computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc1"));
            computeMergeMetrics(ModelMergeResult.fastForward("main", "feature", "abc2"));
            MergeAttemptMetricsResult result =
                computeMergeMetrics(ModelMergeResult.success("main", "feature", "abc3"));

            assertEquals(0.0f, result.mergeFrequencySuccessCorrelation());
        }
    }
}
