package tools.vitruv.framework.vsum.metrics.data;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;

import tools.vitruv.framework.vsum.branch.storage.SemanticChangeType;

/**
 * Basic metrics captured for a single change propagation, computed by
 * {@link tools.vitruv.framework.vsum.metrics.calculation.BasicMetricsCalculation} and
 * accumulated by {@link tools.vitruv.framework.vsum.metrics.storage.BasicMetricsBuffer}.
 *
 * @param calcStart                   when the calculation of the metrics started
 * @param calcStop                    when the calculation of the metrics finished
 * @param fileChangeSize              number of distinct resource URIs touched by the
 *                                    propagation's original and consequential changes.
 * @param elementChangeSize           number of distinct model elements (resolved by UUID)
 *                                    affected by the propagation; unlike
 *                                    {@code elementChangeOperationCount}, multiple changes to
 *                                    the same element collapse into one.
 * @param elementChangeOperationCount number of distinct {@code EChange} instances in the
 *                                    propagation's original and consequential changes.
 * @param modelChangeSize             difference in the number of view-source models between
 *                                    the start and end of the propagation; negative if models
 *                                    were removed.
 * @param propagationMinutes          whole-minutes component of the propagation duration.
 * @param propagationSeconds          whole-seconds-within-the-minute component of the
 *                                    propagation duration.
 * @param propagationMilliseconds     whole-milliseconds-within-the-second component of
 *                                    the propagation duration.
 * @param propagationDuration         the propagation duration at full (nanosecond) precision,
 * @param changeTypeCounts            number of changes observed per {@link SemanticChangeType}.
 */
public record BasicMetricsResult(
    LocalDateTime calcStart,
    LocalDateTime calcStop,
    int fileChangeSize,
    int elementChangeSize,
    int elementChangeOperationCount,
    int modelSizeBefore,
    int modelSizeAfter,
    long propagationMinutes,
    long propagationSeconds,
    long propagationMilliseconds,
    Duration propagationDuration,
    Map<SemanticChangeType, Integer> changeTypeCounts
) implements MetricsResult {

    @Override
    public String toString() {
        Duration d = Duration.between(calcStart, calcStop);
        return "BasicMetricsResult(calculated in " 
        + d.toMinutes() + "m " + d.toSeconds() % 60 + "s " + d.toMillis() % 1000 + "ms " + d.toNanos() / 1000 % 1000 + "μs)"
        + "{"
        + "fileChangeSize=" + fileChangeSize
        + ", elementChangeSize=" + elementChangeSize
        + ", elementChangeOperationCount=" + elementChangeOperationCount
        + ", modelChangeSize=" + (modelSizeAfter - modelSizeBefore) + " (" + modelSizeAfter + "-" + modelSizeBefore + ")"
        + ", propagationTime=" + propagationMinutes + "m " + propagationSeconds + "s "
        + propagationMilliseconds + "ms"
        + ", changeTypeCounts=" + changeTypeCounts
        + "}\n";
    }
    
}
