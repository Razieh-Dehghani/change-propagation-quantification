package tools.vitruv.methodologisttemplate.vsum.metrics;

import java.time.Duration;
import java.time.LocalDateTime;

import tools.vitruv.framework.vsum.metrics.data.BasicMetricsResult;
import tools.vitruv.framework.vsum.metrics.data.MetricsResult;

/**
 * Computes the metrics-calculation overhead of a single change propagation: how much 
 * time computing metrics for that propagation added on top of the framework's own baseline
 * propagation time.
 *
 * <p>
 * The propagation time with metrics calculation ({@code tWM}) is the time from that
 * same reconstructed start until the last metric group computed for this propagation finishes 
 * -- the latest {@code calcStop()} among all {@link MetricsResult}s produced for the propagation.
 */
public final class PropagationOverheadCalculation {

    private PropagationOverheadCalculation() {
    }

    /**
     * Computes the metrics-calculation overhead for one change propagation.
     *
     * @param basicResult  the {@link BasicMetricsResult} computed for the propagation; carries
     *                     the baseline propagation time.
     * @param otherResults every other {@link MetricsResult} computed for the same propagation
     *                     (e.g. propagation behaviour and consistency outcome results);
     *                     {@code null} entries are ignored.
     * @return the computed {@link PropagationOverheadResult}.
     */
    public static PropagationOverheadResult computeMetrics(
        BasicMetricsResult basicResult, MetricsResult... otherResults) {

        Duration tBL = basicResult.propagationDuration();

        LocalDateTime propagationStart = basicResult.calcStart().minus(tBL);

        LocalDateTime latestCalcStop = basicResult.calcStop();
        if (otherResults != null) {
            for (MetricsResult result : otherResults) {
                if (result != null && result.calcStop().isAfter(latestCalcStop)) {
                    latestCalcStop = result.calcStop();
                }
            }
        }

        Duration tWM = Duration.between(propagationStart, latestCalcStop);
        Duration overhead = tWM.minus(tBL);
        double relativeOverhead = tBL.isZero() ? 0.0 : (double) overhead.toNanos() / tBL.toNanos();

        return new PropagationOverheadResult(tBL, tWM, overhead, relativeOverhead);
    }
}
