package tools.vitruv.methodologisttemplate.vsum.metrics;

import java.time.Duration;

/**
 * Metrics-calculation overhead of a single change propagation, as computed by
 * {@link PropagationOverheadCalculation}.
 *
 * @param tBL               baseline propagation time: how long the framework itself took to
 *                           propagate the change, without any metrics calculation.
 * @param tWM                propagation time with metrics: wall-clock time from the start of the
 *                           propagation until every metric group computed for it has finished
 *                           calculating.
 * @param overhead           absolute metrics-calculation overhead, {@code tWM - tBL}.
 * @param relativeOverhead   {@code overhead} relative to {@code tBL} (e.g. {@code 0.05} means
 *                           metrics calculation added 5% on top of the baseline propagation time).
 */
public record PropagationOverheadResult(
    Duration tBL,
    Duration tWM,
    Duration overhead,
    double relativeOverhead
) {

    @Override
    public String toString() {
        return "PropagationOverheadResult{"
            + "tBaseline=" + format(tBL)
            + ", tPropagationWithMetrics=" + format(tWM)
            + ", overhead=" + format(overhead)
            + ", relativeOverhead=" + String.format("%.2f%%", relativeOverhead * 100)
            + "}\n";
    }

    private static String format(Duration d) {
        long min = d.toMinutes() % 60;
        long sec = d.toSeconds() % 60;
        long millis = d.toMillis() % 1000;
        long micros = d.toNanos() / 1000 % 1000;
        return min + "m " + sec + "s " + millis + "ms " + micros + "μs";
    }
}
