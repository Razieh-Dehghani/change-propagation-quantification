package tools.vitruv.framework.vsum.metrics.data;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Merge-attempt metrics computed by
 * {@link tools.vitruv.framework.vsum.metrics.calculation.MergeAttemptMetricsCalculation} for a
 * single completed merge attempt, and accumulated by
 * {@link tools.vitruv.framework.vsum.metrics.storage.MergeAttemptMetricsBuffer}.
 *
 * @param calcStart                       when the calculation of the metrics started
 * @param calcStop                        when the calculation of the metrics finished
 * @param windowStart                     start of the calendar day over which {@code mergeAttempts} 
 *                                        and {@code mergeFrequency} are accumulated.
 * @param mergeAttempts                   number of merge attempts observed since {@code windowStart}.
 * @param branchesMergeSuccessRate        share of merge attempts since {@code windowStart} that
 *                                         resolved as {@code SUCCESS} or {@code FAST_FORWARD}.
 * @param mergeFrequency                  merge attempts since {@code windowStart} per second.
 * @param mergeFrequencySuccessCorrelation Pearson correlation between the paired
 *                                         {@code mergeFrequency}/{@code branchesMergeSuccessRate}
 *                                         samples observed across merge attempts so far.
 */
public record MergeAttemptMetricsResult(
    LocalDateTime calcStart,
    LocalDateTime calcStop,
    LocalDateTime windowStart,
    int mergeAttempts,
    float branchesMergeSuccessRate,
    float mergeFrequency,
    float mergeFrequencySuccessCorrelation
) implements MetricsResult {


  private String printTimeWindow() {
    Duration d = Duration.between(windowStart, calcStart);
    long hours = d.toHours();
    long min = d.toMinutes() % 60;
    long sec = d.toSeconds() % 60; 
    long millsec = d.toMillis() % 1000; 
    return  hours + "h " + min + "m " + sec + "s " + millsec + "ms"; 
  }

  @Override
  public String toString() {
    Duration d = Duration.between(calcStart, calcStop);
    return "MergeAttemptMetricsResult (calculated in " 
        + d.toMinutes() + "m " + d.toSeconds() % 60 + "s " + d.toMillis() % 1000 + "ms " + d.toNanos() / 1000 % 1000 + "μs)"
        + "{"
        + "branchesMergeSuccessRate=" + branchesMergeSuccessRate
        + ", mergeFrequency=" + mergeFrequency
          + " =>" + mergeAttempts + " MergeAttempts in " + printTimeWindow()
        + ", mergeFrequencySuccessCorrelation=" + mergeFrequencySuccessCorrelation
        + "}\n";
  }
}
