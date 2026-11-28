package tools.vitruv.framework.vsum.metrics.data;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Result of a single consistency outcome metrics calculation, as computed by
 * {@link tools.vitruv.framework.vsum.metrics.calculation.ConsistencyOutcomeMetricsCalculation} and 
 * accumulated by {@link tools.vitruv.framework.vsum.metrics.storage.ConsistencyOutcomeBuffer}.
 * 
 * @param calcStart                   when the calculation of the metrics started
 * @param calcStop                    when the calculation of the metrics finished
 * @param consistencyViolationCount     number of violated consistency constraints after propagation
 * @param consistencyPreservationScope  fraction (0.0-1.0) of consistency constraints that remain valid after propagation
 */
public record ConsistencyOutcomeMetricsResult(
    LocalDateTime calcStart,
    LocalDateTime calcStop,
    int consistencyViolationCount,
    float consistencyPreservationScope
) implements MetricsResult {

    @Override
    public String toString(){
        Duration d = Duration.between(calcStart, calcStop);
        return "ConsistencyOutcomeMetricsResult(calculated in " 
        + d.toMinutes() + "m " + d.toSeconds() % 60 + "s " + d.toMillis() % 1000 + "ms " + d.toNanos() / 1000 % 1000 + "μs)"
        + "{"
        + "consistencyViolationCount=" + consistencyViolationCount
        + ", consistencyPreservationScope=" + consistencyPreservationScope
        + "}\n";
    }
}
