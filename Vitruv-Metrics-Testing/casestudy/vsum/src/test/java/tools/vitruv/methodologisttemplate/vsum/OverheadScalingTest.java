package tools.vitruv.methodologisttemplate.vsum;

import brakesystem.BrakeDisk;
import brakesystem.Brakesystem;
import brakesystem.BrakesystemFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.vitruv.framework.vsum.metrics.data.BasicMetricsResult;
import tools.vitruv.framework.vsum.metrics.data.ConsistencyOutcomeMetricsResult;
import tools.vitruv.framework.vsum.metrics.data.PropagationBehaviourMetricsResult;
import tools.vitruv.methodologisttemplate.vsum.metrics.PropagationOverheadCalculation;
import tools.vitruv.methodologisttemplate.vsum.metrics.PropagationOverheadResult;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Measures how the overhead of metric collection develops with the size of the model and of
 * the change. The brake system of the case study is extended to {@code n} brake disks, and two
 * kinds of propagation are measured:
 *
 * <ul>
 *   <li><b>single</b>: the diameter of one disk changes (the change of S1 on a larger model);
 *   <li><b>bulk</b>: the diameter of every disk changes in one commit, so the change grows
 *       with the model.
 * </ul>
 *
 * <p>Each measurement is repeated {@link #REPETITIONS} times after {@link #WARM_UP} discarded
 * warm-up runs. The overhead is reported twice: for all metrics, and without the consistency
 * outcome metrics, which re-check every constraint of the model after each propagation. The
 * test prints one line per configuration, starting with {@code SCALING}, in CSV format.
 */
@DisplayName("Overhead of metric collection for growing models and changes")
class OverheadScalingTest extends AbstractBrakeCaseStudyTest {

    private static final int WARM_UP = 10;
    private static final int REPETITIONS = 10;

    @Test
    @DisplayName("1 brake disk (model of S1)")
    void overheadFor1Disk() {
        measure(1);
    }

    @Test
    @DisplayName("10 brake disks")
    void overheadFor10Disks() {
        measure(10);
    }

    @Test
    @DisplayName("100 brake disks")
    void overheadFor100Disks() {
        measure(100);
    }

    @Test
    @DisplayName("1000 brake disks")
    void overheadFor1000Disks() {
        measure(1000);
    }

    private void measure(int numberOfDisks) {
        growTo(numberOfDisks);
        report(numberOfDisks, "single", 1, false);
        if (numberOfDisks > 1) {
            report(numberOfDisks, "bulk", numberOfDisks, true);
        }
    }

    /** Adds brake disks in one commit until the model contains {@code numberOfDisks} disks. */
    private void growTo(int numberOfDisks) {
        if (numberOfDisks < 2) {
            return; // the initial state of the case study already contains one disk
        }
        modifyView(getBrakesystemView(), v -> {
            Brakesystem bs = v.getRootObjects(Brakesystem.class).iterator().next();
            for (int i = 2; i <= numberOfDisks; i++) {
                BrakeDisk disk = BrakesystemFactory.eINSTANCE.createBrakeDisk();
                disk.setId("disk" + i);
                disk.setDiameterInMM(320.0f);
                disk.setBrakeDiskThicknessInMM(28.0f);
                disk.setVentilated(true);
                bs.getBrakeComponents().add(disk);
            }
        });
        drainAll();
    }

    private void report(int numberOfDisks, String kind, int expectedOriginalChanges, boolean allDisks) {
        double baselineMicros = 0;
        double overheadMicros = 0;
        double relativeOverhead = 0;
        double relativeOverheadWithoutConsistency = 0;
        for (int run = 0; run < WARM_UP + REPETITIONS; run++) {
            float newDiameter = 321.0f + run;
            modifyView(getBrakesystemView(), v -> {
                Brakesystem bs = v.getRootObjects(Brakesystem.class).iterator().next();
                bs.getBrakeComponents().stream()
                        .filter(c -> c instanceof BrakeDisk && (allDisks || "disk1".equals(c.getId())))
                        .forEach(c -> ((BrakeDisk) c).setDiameterInMM(newDiameter));
            });

            BasicMetricsResult basic = last(basicMetricsBuffer.drain());
            PropagationBehaviourMetricsResult behaviour = last(propBehaviourMetricsBuffer.drain());
            ConsistencyOutcomeMetricsResult consistency = last(consOutcomMetricsBuffer.drain());
            assertEquals(2 * expectedOriginalChanges, basic.elementChangeOperationCount(),
                    "every changed disk diameter entails one CAD parameter update");
            assertEquals(0, consistency.consistencyViolationCount(),
                    "brake system and CAD model must be consistent after propagation");

            if (run >= WARM_UP) {
                PropagationOverheadResult overhead =
                        PropagationOverheadCalculation.computeMetrics(basic, behaviour, consistency);
                baselineMicros += overhead.tBL().toNanos() / 1_000.0;
                overheadMicros += overhead.overhead().toNanos() / 1_000.0;
                relativeOverhead += overhead.relativeOverhead();
                relativeOverheadWithoutConsistency +=
                        PropagationOverheadCalculation.computeMetrics(basic, behaviour).relativeOverhead();
            }
        }
        System.out.println(String.format(Locale.ROOT,
                "SCALING,disks=%d,change=%s,atomic_changes=%d,mean_propagation_ms=%.3f,mean_overhead_ms=%.3f,mean_relative_overhead_percent=%.2f,mean_relative_overhead_without_consistency_percent=%.2f",
                numberOfDisks, kind, 2 * expectedOriginalChanges,
                baselineMicros / REPETITIONS / 1_000.0, overheadMicros / REPETITIONS / 1_000.0,
                100.0 * relativeOverhead / REPETITIONS,
                100.0 * relativeOverheadWithoutConsistency / REPETITIONS));
    }

    private void drainAll() {
        basicMetricsBuffer.drain();
        propBehaviourMetricsBuffer.drain();
        consOutcomMetricsBuffer.drain();
    }

    private static <T> T last(List<T> results) {
        return results.get(results.size() - 1);
    }
}
