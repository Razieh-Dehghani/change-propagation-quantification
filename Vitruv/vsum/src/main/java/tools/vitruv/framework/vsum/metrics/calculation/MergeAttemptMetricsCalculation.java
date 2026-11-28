package tools.vitruv.framework.vsum.metrics.calculation;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import tools.vitruv.framework.vsum.branch.data.ModelMergeResult;
import tools.vitruv.framework.vsum.metrics.data.MergeAttemptMetricsResult;

/**
 * Computes merge-attempt metrics (Branches Merge Success Rate, Merge Frequency, Merge
 * Frequency-Success Correlation) across the merge attempts observed so far and returns them as a
 * {@link MergeAttemptMetricsResult}.
 *
 * <p>
 * Maintains running counters and sample history across calls to {@link #computeMetrics}, so a
 * single instance must be reused for the lifetime of the observation window rather than
 * recreated per merge attempt. The observation window used for Merge Frequency resets at
 * midnight.
 *
 * <p>
 * Driven by {@link tools.vitruv.framework.vsum.metrics.storage.MergeAttemptMetricsBuffer}.
 */
public class MergeAttemptMetricsCalculation {

  // counters for Branch Merge Success Rate
  private int bSucc = 0;
  private int bFf = 0;
  private int bConflict = 0;
  private int bFailed = 0;

  // observation window for Merge Frequency, anchored to the calendar day so it
  // resets at midnight rather than 24h after whichever merge attempt happened to be first
  private LocalDate windowDay;

  // paired (MF, BMSR) samples, one per merge attempt, for Merge Frequency-Success Correlation
  private final List<Double> mfSamples = new ArrayList<>();
  private final List<Double> bmsrSamples = new ArrayList<>();

  /**
   * Computes the merge-attempt metrics (Branches Merge Success Rate, Merge Frequency,
   * Merge Frequency-Success Correlation) for a single completed merge attempt and writes
   * them into {@code result}.
   *
   * @param mergeResult the outcome of the merge attempt; {@code null} performs a read-only
   *                     snapshot of the current running values without recording an attempt.
   */
  public MergeAttemptMetricsResult computeMetrics(ModelMergeResult mergeResult) {
    LocalDateTime calcStart = LocalDateTime.now();

    LocalDate today = LocalDate.now();
    if (windowDay == null) {
      windowDay = today;
    } else if (!today.equals(windowDay)) {
      resetWindow();
      windowDay = today;
    }
    float branchesMergeSuccessRate = computeBranchesMergeSuccessRate(mergeResult);
    float mergeFrequency = computeMergeFrequency();
    LocalDateTime windowStart = windowDay.atStartOfDay();
    int mergeAttempts = bSucc + bFf + bConflict + bFailed;
    float mergeFrequencySuccessCorrelation = computeMergeFrequencySuccessCorrelation(mergeResult, mergeFrequency, branchesMergeSuccessRate);

    LocalDateTime calcStop = LocalDateTime.now();

    return new MergeAttemptMetricsResult(
      calcStart, calcStop, windowStart, mergeAttempts, branchesMergeSuccessRate, mergeFrequency, mergeFrequencySuccessCorrelation
    );
  }

  private void resetWindow() {
    windowDay = null;
    bSucc = 0;
    bFf = 0;
    bConflict = 0;
    bFailed = 0;
  }


  // --- Branches Merge Success Rate ----
  private float computeBranchesMergeSuccessRate(ModelMergeResult mergeResult) {
    if (mergeResult != null) {
      switch (mergeResult.getStatus()) {
        case SUCCESS -> bSucc++;
        case FAST_FORWARD -> bFf++;
        case CONFLICTING -> bConflict++;
        case FAILED -> bFailed++;
      }
    }
    int total = bSucc + bFf + bConflict + bFailed;
    return total == 0 ? 0f : (float) (bSucc + bFf) / total;
  }

  // ---- Merge Frequency ----
  private float computeMergeFrequency() {
    int bTotal = bSucc + bFf + bConflict + bFailed;
    if (bTotal == 0) {
      return 0f;
    }
    double deltaMinutes = Duration.between(windowDay.atStartOfDay(), LocalDateTime.now()).toMinutes() / 60.0;
    return deltaMinutes <= 0 ? 0f : (float) (bTotal / deltaMinutes);
  }

  // ---- Merge Frequency-Success Correlation ----
  private float computeMergeFrequencySuccessCorrelation(ModelMergeResult mergeResult,
      float mergeFrequency, float branchesMergeSuccessRate) {
    if (mergeResult != null) {
      mfSamples.add((double) mergeFrequency);
      bmsrSamples.add((double) branchesMergeSuccessRate);
    }
    return pearsonCorrelation(mfSamples, bmsrSamples);
  }

  private float pearsonCorrelation(List<Double> xs, List<Double> ys) {
    int n = xs.size();
    if (n < 2) {
      return 0f;
    }
    double meanX = xs.stream().mapToDouble(Double::doubleValue).average().orElse(0);
    double meanY = ys.stream().mapToDouble(Double::doubleValue).average().orElse(0);

    double covariance = 0;
    double varianceX = 0;
    double varianceY = 0;
    for (int i = 0; i < n; i++) {
      double dx = xs.get(i) - meanX;
      double dy = ys.get(i) - meanY;
      covariance += dx * dy;
      varianceX += dx * dx;
      varianceY += dy * dy;
    }

    double denominator = Math.sqrt(varianceX * varianceY);
    return denominator == 0 ? 0f : (float) (covariance / denominator);
  }
}
