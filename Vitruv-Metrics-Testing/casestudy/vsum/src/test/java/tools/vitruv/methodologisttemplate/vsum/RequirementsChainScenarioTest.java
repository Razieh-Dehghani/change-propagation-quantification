package tools.vitruv.methodologisttemplate.vsum;

import brakesystem.BrakeComponent;
import brakesystem.BrakeDisk;
import brakesystem.Brakesystem;
import mir.reactions.brakesystem2cad.Brakesystem2cadChangePropagationSpecification;
import mir.reactions.brakesystem2requirements.Brakesystem2requirementsChangePropagationSpecification;
import mir.reactions.cad2brakesystem.Cad2brakesystemChangePropagationSpecification;
import mir.reactions.requirements2brakesystem.Requirements2brakesystemChangePropagationSpecification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import requirements.MinDiskDiameterRequirement;
import requirements.RequirementsFactory;
import requirements.RequirementsSpecification;
import tools.vitruv.change.propagation.ChangePropagationSpecification;
import tools.vitruv.framework.views.CommittableView;
import tools.vitruv.framework.views.ViewTypeFactory;
import tools.vitruv.framework.vsum.metrics.calculation.ConstraintCheckSummary;
import tools.vitruv.framework.vsum.metrics.data.BasicMetricsResult;
import tools.vitruv.framework.vsum.metrics.data.ConsistencyOutcomeMetricsResult;
import tools.vitruv.framework.vsum.metrics.data.PropagationBehaviourMetricsResult;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * S8: a three-model propagation chain. A requirements model is added to the V-SUM of the case
 * study, so that a change can propagate in two steps (requirements -> brake system -> CAD) and
 * one original change can entail several consequential changes in the next model.
 *
 * <p>Initial state: the baseline of S1-S7 (sensor1, caliper1, disk1 with a diameter of 320 mm),
 * a second disk (disk2, 310 mm), and the requirement R1 "every brake disk has a diameter of at
 * least 300 mm".
 */
@DisplayName("Case study (brake system): S8 requirements chain")
class RequirementsChainScenarioTest extends AbstractBrakeCaseStudyTest {

    @Override
    protected List<ChangePropagationSpecification> changePropagationSpecifications() {
        return List.of(
                new Brakesystem2cadChangePropagationSpecification(),
                new Cad2brakesystemChangePropagationSpecification(),
                new Brakesystem2requirementsChangePropagationSpecification(),
                new Requirements2brakesystemChangePropagationSpecification());
    }

    @BeforeEach
    void setUpRequirements() throws Exception {
        addDisk("disk2", 310.0f, 26.0f, false);
        modifyView(getRequirementsView(), v -> {
            RequirementsSpecification specification =
                    v.getRootObjects(RequirementsSpecification.class).iterator().next();
            MinDiskDiameterRequirement requirement =
                    RequirementsFactory.eINSTANCE.createMinDiskDiameterRequirement();
            requirement.setId("R1");
            requirement.setDescription("Every brake disk has at least the given diameter.");
            requirement.setMinDiameterInMM(300.0f);
            specification.getRequirements().add(requirement);
        });
        commitAndWaitForChangelog("initial: add disk2 and requirement R1", BRANCH_MAIN);

        // Discard metrics captured while establishing the initial state.
        basicMetricsBuffer.drain();
        consOutcomMetricsBuffer.drain();
        propBehaviourMetricsBuffer.drain();
    }

    /**
     * S8: the required minimum disk diameter is raised from 300 mm to 330 mm. Both disks
     * (320 mm and 310 mm) are below the new minimum, so the requirements rule enlarges both
     * (step 1, one-to-many), and each of these updates is propagated to the CAD model by the
     * disk diameter rule (step 2). Each CAD update finally triggers the reverse guard, which
     * changes nothing.
     *
     * <p>Expected: 1 original and 4 consequential changes on 5 elements in 3 files; 5 rule
     * executions (1 requirements rule, 2 disk diameter rules, 2 reverse guards); propagation
     * depth 2.
     */
    @Test
    @DisplayName("S8: a requirement change propagates via the brake system to the CAD model")
    void s8RequirementChangePropagatesInTwoSteps() throws Exception {
        modifyView(getRequirementsView(), v -> {
            RequirementsSpecification specification =
                    v.getRootObjects(RequirementsSpecification.class).iterator().next();
            ((MinDiskDiameterRequirement) specification.getRequirements().get(0)).setMinDiameterInMM(330.0f);
        });
        commitAndWaitForChangelog("S8: raise minimum disk diameter 300 -> 330", BRANCH_MAIN);

        // Brake system: both disks were enlarged to the new minimum.
        assertEquals(330.0f, getDisk("disk1").getDiameterInMM(), 0.001f,
                "S8: disk1.diameterInMM must be 330.0 after the requirement change");
        assertEquals(330.0f, getDisk("disk2").getDiameterInMM(), 0.001f,
                "S8: disk2.diameterInMM must be 330.0 after the requirement change");

        // CAD: the second propagation step updated both parameters.
        assertEquals(330.0f, getNumericParamValue("disk1", "Diameter"), 0.001f,
                "S8: CAD Diameter for disk1 must be 330.0");
        assertEquals(330.0f, getNumericParamValue("disk2", "Diameter"), 0.001f,
                "S8: CAD Diameter for disk2 must be 330.0");

        BasicMetricsResult metrics = drainBasicMetricsForLastCommit("S8");
        assertEquals(3, metrics.fileChangeSize(),
                "S8: three files change (requirements, brake system, CAD)");
        assertEquals(5, metrics.elementChangeSize(),
                "S8: five elements change (requirement, two disks, two CAD parameters)");
        assertEquals(5, metrics.elementChangeOperationCount(),
                "S8: five atomic changes (1 original, 4 consequential)");

        ConsistencyOutcomeMetricsResult consistencyMetrics = drainConsistencyMetricsForLastCommit("S8");
        assertEquals(0, consistencyMetrics.consistencyViolationCount(),
                "S8: no consistency constraint may be violated after propagation");
        assertEquals(1.0f, consistencyMetrics.consistencyPreservationScope(), 0.001f,
                "S8: consistency preservation score must be 1.0");

        PropagationBehaviourMetricsResult propMetrics = drainPropagationBehaviourMetricsForLastCommit("S8");
        assertEquals(5, propMetrics.executedCPRCount(),
                "S8: five rule executions (1 requirements rule, 2 disk diameter rules, 2 reverse guards)");
        assertEquals(0.8f, propMetrics.impactScope(), 0.001f,
                "S8: four of five changes are consequential");
        assertEquals(2, propMetrics.propagationDepth(),
                "S8: the change propagates in two steps (requirements -> brake system -> CAD)");

        printPropagationOverhead("S8", metrics, propMetrics, consistencyMetrics);
    }

    /**
     * Adds, to the constraints between brake system and CAD model, one constraint per brake
     * disk and requirement: the disk is not smaller than the required minimum diameter.
     */
    @Override
    protected ConstraintCheckSummary checkBrakeSystemConsistency() {
        ConstraintCheckSummary brakeAndCad = super.checkBrakeSystemConsistency();
        int evaluated = brakeAndCad.totalEvaluated();
        int violated = brakeAndCad.violated();

        Brakesystem brakesystem = findRoot(Brakesystem.class);
        RequirementsSpecification specification = findRoot(RequirementsSpecification.class);
        for (requirements.Requirement requirement : specification.getRequirements()) {
            if (requirement instanceof MinDiskDiameterRequirement minDiameter) {
                for (BrakeComponent component : brakesystem.getBrakeComponents()) {
                    if (component instanceof BrakeDisk disk) {
                        evaluated++;
                        if (disk.getDiameterInMM() < minDiameter.getMinDiameterInMM() - 0.001f) violated++;
                    }
                }
            }
        }
        return new ConstraintCheckSummary(evaluated, violated);
    }

    private CommittableView getRequirementsView() {
        var selector = rawModel.createSelector(ViewTypeFactory.createIdentityMappingViewType("brakecase"));
        selector.getSelectableElements().stream()
                .filter(e -> e instanceof RequirementsSpecification)
                .forEach(e -> selector.setSelected(e, true));
        return selector.createView().withChangeRecordingTrait();
    }
}
